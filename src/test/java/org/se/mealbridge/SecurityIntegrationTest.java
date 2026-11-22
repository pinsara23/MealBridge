package org.se.mealbridge;

import com.jayway.jsonpath.JsonPath;
import io.jsonwebtoken.security.WeakKeyException;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.se.mealbridge.entity.AdminEntity;
import org.se.mealbridge.entity.PasswordResetToken;
import org.se.mealbridge.entity.RestaurantEntity;
import org.se.mealbridge.entity.VolunteerEntity;
import org.se.mealbridge.repository.*;
import org.se.mealbridge.security.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regression tests for the access-control fixes. Needs a PostgreSQL/PostGIS database
 * (see DB_URL / DB_USERNAME / DB_PASSWORD); CI provides one as a service container.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired JwtUtil jwtUtil;
    @Autowired PasswordEncoder encoder;
    @Autowired RestaurantRepository restaurantRepository;
    @Autowired VolunteerRepository volunteerRepository;
    @Autowired AdminRepository adminRepository;
    @Autowired DonationRepository donationRepository;
    @Autowired PasswordResetTokenRepository resetTokenRepository;

    @MockitoBean JavaMailSender mailSender; // never send real email from tests

    private final List<Long> restaurants = new ArrayList<>();
    private final List<Long> volunteers = new ArrayList<>();
    private final List<Long> admins = new ArrayList<>();
    private final List<String> resetTokens = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        donationRepository.deleteAll(donationRepository.findAll().stream()
                .filter(d -> restaurants.contains(d.getDonor().getId())).toList());
        restaurants.forEach(restaurantRepository::deleteById);
        volunteers.forEach(volunteerRepository::deleteById);
        admins.forEach(adminRepository::deleteById);
        resetTokens.forEach(t -> resetTokenRepository.findByToken(t).ifPresent(resetTokenRepository::delete));
    }

    // ---------- helpers
    private RestaurantEntity newRestaurant() {
        RestaurantEntity r = new RestaurantEntity();
        r.setBusinessName("Test Kitchen");
        r.setEmail("r-" + UUID.randomUUID() + "@test.com");
        r.setPhoneNumber("0771234567");
        r.setPassword(encoder.encode("pw"));
        r = restaurantRepository.save(r);
        restaurants.add(r.getId());
        return r;
    }

    private VolunteerEntity newVolunteer() {
        VolunteerEntity v = new VolunteerEntity();
        v.setOrganizationName("Helpers");
        v.setEmail("v-" + UUID.randomUUID() + "@test.com");
        v.setPhoneNumber("0716585486");
        v.setPassword(encoder.encode("old-pw"));
        v.setVerified(true);
        v = volunteerRepository.save(v);
        volunteers.add(v.getId());
        return v;
    }

    private AdminEntity newAdmin() {
        AdminEntity a = new AdminEntity();
        a.setUserName("admin-" + UUID.randomUUID());
        a.setPassword(encoder.encode("pw"));
        a = adminRepository.save(a);
        admins.add(a.getId());
        return a;
    }

    private String bearer(String subject, String role) {
        return "Bearer " + jwtUtil.generateToken(subject, role);
    }

    // ---------- admin lockdown
    @Test
    void adminRegister_withoutToken_isForbidden() throws Exception {
        mvc.perform(post("/api/admin/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userName\":\"evil\",\"password\":\"x\"}"))
                .andExpect(status().isForbidden());
        assertThat(adminRepository.findByUserName("evil")).isEmpty();
    }

    @Test
    void adminEndpoints_withVolunteerToken_areForbidden() throws Exception {
        VolunteerEntity v = newVolunteer();
        mvc.perform(get("/api/admin/stats/volunteers").header("Authorization", bearer(v.getEmail(), "ROLE_VOLUNTEER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/update-password/1/new").param("password", "hacked")
                        .header("Authorization", bearer(v.getEmail(), "ROLE_VOLUNTEER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminRegister_withAdminToken_works() throws Exception {
        AdminEntity admin = newAdmin();
        String newName = "second-" + UUID.randomUUID();
        mvc.perform(post("/api/admin/register").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer(admin.getUserName(), "ROLE_ADMIN"))
                        .content("{\"userName\":\"" + newName + "\",\"password\":\"x\"}"))
                .andExpect(status().isOk());
        adminRepository.findByUserName(newName).ifPresent(a -> admins.add(a.getId()));
        assertThat(adminRepository.findByUserName(newName)).isPresent();
    }

    // ---------- ownership checks
    @Test
    void volunteer_cannotUpdateAnotherVolunteer_butCanUpdateSelf() throws Exception {
        VolunteerEntity a = newVolunteer();
        VolunteerEntity b = newVolunteer();
        String tokenA = bearer(a.getEmail(), "ROLE_VOLUNTEER");

        mvc.perform(put("/api/volunteer/update/" + b.getId()).contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", tokenA).content("{\"organizationName\":\"hijacked\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/volunteer/update/" + a.getId()).contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", tokenA).content("{\"organizationName\":\"renamed\"}"))
                .andExpect(status().isOk());

        assertThat(volunteerRepository.findById(b.getId()).orElseThrow().getOrganizationName()).isEqualTo("Helpers");
        assertThat(volunteerRepository.findById(a.getId()).orElseThrow().getOrganizationName()).isEqualTo("renamed");
    }

    @Test
    void restaurant_cannotPostDonationForAnotherRestaurant() throws Exception {
        RestaurantEntity mine = newRestaurant();
        RestaurantEntity other = newRestaurant();
        String body = "{\"foodDescription\":\"rice\",\"quantityKg\":2.0,\"hoursValid\":3,\"restaurantId\":%d}";

        mvc.perform(post("/api/donations").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer(mine.getEmail(), "ROLE_RESTAURANT"))
                        .content(body.formatted(other.getId())))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/donations").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer(mine.getEmail(), "ROLE_RESTAURANT"))
                        .content(body.formatted(mine.getId())))
                .andExpect(status().isOk());
    }

    @Test
    void volunteer_cannotClaimOnBehalfOfAnotherVolunteer() throws Exception {
        VolunteerEntity a = newVolunteer();
        VolunteerEntity b = newVolunteer();
        mvc.perform(put("/api/donations/1/claim").param("vId", String.valueOf(b.getId()))
                        .header("Authorization", bearer(a.getEmail(), "ROLE_VOLUNTEER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void restaurantAnalytics_areOwnerOnly() throws Exception {
        RestaurantEntity mine = newRestaurant();
        RestaurantEntity other = newRestaurant();
        String token = bearer(mine.getEmail(), "ROLE_RESTAURANT");
        mvc.perform(get("/api/analytic/donations/count/total/restaurant/" + other.getId()).header("Authorization", token))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/analytic/donations/count/total/restaurant/" + mine.getId()).header("Authorization", token))
                .andExpect(status().isOk());
    }

    // ---------- data leaks / mass assignment
    @Test
    void volunteerRegister_doesNotReturnPasswordHash_andIgnoresClientId() throws Exception {
        VolunteerEntity victim = newVolunteer();
        String email = "new-" + UUID.randomUUID() + "@test.com";
        String body = "{\"id\":%d,\"organizationName\":\"Attacker\",\"email\":\"%s\",\"phoneNumber\":\"0711111111\",\"password\":\"pw\"}"
                .formatted(victim.getId(), email);

        MvcResult res = mvc.perform(post("/api/volunteer/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        String json = res.getResponse().getContentAsString();

        Number newId = JsonPath.read(json, "$.id");
        volunteers.add(newId.longValue());
        assertThat((Object) JsonPath.read(json, "$.password")).isNull();
        assertThat(newId.longValue()).isNotEqualTo(victim.getId());
        // the victim's account must be untouched
        assertThat(volunteerRepository.findById(victim.getId()).orElseThrow().getOrganizationName()).isEqualTo("Helpers");
    }

    @Test
    void publicFeed_hidesPickupTokens() throws Exception {
        RestaurantEntity r = newRestaurant();
        VolunteerEntity v = newVolunteer();
        MvcResult created = mvc.perform(post("/api/donations").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer(r.getEmail(), "ROLE_RESTAURANT"))
                        .content("{\"foodDescription\":\"rice\",\"quantityKg\":2.0,\"hoursValid\":3,\"restaurantId\":" + r.getId() + "}"))
                .andExpect(status().isOk()).andReturn();
        String token = JsonPath.read(created.getResponse().getContentAsString(), "$.pickupToken");
        assertThat(token).isNotBlank();

        String feed = mvc.perform(get("/api/donations/feed").header("Authorization", bearer(v.getEmail(), "ROLE_VOLUNTEER")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(feed).doesNotContain(token);
    }

    // ---------- password handling
    @Test
    void volunteerChangePassword_requiresCorrectOldPassword() throws Exception {
        VolunteerEntity v = newVolunteer();
        String auth = bearer(v.getEmail(), "ROLE_VOLUNTEER");

        String wrong = mvc.perform(post("/api/volunteer/update/password/" + v.getId())
                        .param("oldPassword", "not-my-password").param("newPassword", "new-pw").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(wrong).isEqualTo("false");
        assertThat(encoder.matches("old-pw", volunteerRepository.findById(v.getId()).orElseThrow().getPassword())).isTrue();

        String right = mvc.perform(post("/api/volunteer/update/password/" + v.getId())
                        .param("oldPassword", "old-pw").param("newPassword", "new-pw").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(right).isEqualTo("true");
        assertThat(encoder.matches("new-pw", volunteerRepository.findById(v.getId()).orElseThrow().getPassword())).isTrue();
    }

    @Test
    void expiredPasswordResetToken_isRejected() {
        VolunteerEntity v = newVolunteer();
        PasswordResetToken t = new PasswordResetToken("expired-" + UUID.randomUUID(), "VOLUNTEER", v.getEmail());
        t.setExpiryDate(LocalDateTime.now().minusMinutes(1));
        resetTokenRepository.save(t);
        resetTokens.add(t.getToken());

        assertThatThrownBy(() -> mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + t.getToken() + "\",\"newPassword\":\"hacked\"}")))
                .hasRootCauseInstanceOf(RuntimeException.class)
                .isInstanceOf(ServletException.class);
        assertThat(encoder.matches("old-pw", volunteerRepository.findById(v.getId()).orElseThrow().getPassword())).isTrue();
    }

    // ---------- JWT key handling
    @Test
    void jwtKey_mustBeStrong_andTokensSurviveRestartWithSameSecret() {
        assertThatThrownBy(() -> new JwtUtil("too-short")).isInstanceOf(WeakKeyException.class);

        String secret = "unit-test-secret-that-is-definitely-longer-than-32-bytes";
        String token = new JwtUtil(secret).generateToken("someone@test.com", "ROLE_VOLUNTEER");
        assertThat(new JwtUtil(secret).extractUsername(token)).isEqualTo("someone@test.com"); // "after restart"
        assertThatThrownBy(() -> new JwtUtil(secret + "-different").extractUsername(token)).isNotNull();
    }
}
