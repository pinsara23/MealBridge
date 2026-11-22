package org.se.mealbridge.security;

import org.se.mealbridge.repository.DonationRepository;
import org.se.mealbridge.repository.RestaurantRepository;
import org.se.mealbridge.repository.VolunteerRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Ownership checks used from {@code @PreAuthorize("@access.restaurant(#id)")} expressions.
 * Without these, any logged-in user could read or modify any other user's data by changing an id.
 *
 * <ul>
 *   <li>{@code restaurant(id)} / {@code volunteer(id)}: caller must BE that account (strict, used for writes)</li>
 *   <li>{@code restaurantOrAdmin(id)} / {@code volunteerOrAdmin(id)}: same, but admins may also read</li>
 * </ul>
 */
@Component("access")
public class AccessGuard {

    private final RestaurantRepository restaurantRepository;
    private final VolunteerRepository volunteerRepository;
    private final DonationRepository donationRepository;

    public AccessGuard(RestaurantRepository restaurantRepository,
                       VolunteerRepository volunteerRepository,
                       DonationRepository donationRepository) {
        this.restaurantRepository = restaurantRepository;
        this.volunteerRepository = volunteerRepository;
        this.donationRepository = donationRepository;
    }

    private Authentication auth() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private String caller() {
        Authentication a = auth();
        return (a == null || !a.isAuthenticated()) ? null : a.getName();
    }

    public boolean admin() {
        Authentication a = auth();
        return a != null && a.getAuthorities().stream().anyMatch(g -> "ROLE_ADMIN".equals(g.getAuthority()));
    }

    public boolean restaurant(Long id) {
        String me = caller();
        return me != null && id != null
                && restaurantRepository.findById(id).map(r -> me.equals(r.getEmail())).orElse(false);
    }

    public boolean volunteer(Long id) {
        String me = caller();
        return me != null && id != null
                && volunteerRepository.findById(id).map(v -> me.equals(v.getEmail())).orElse(false);
    }

    public boolean restaurantOrAdmin(Long id) {
        return admin() || restaurant(id);
    }

    public boolean volunteerOrAdmin(Long id) {
        return admin() || volunteer(id);
    }

    /** The caller is the volunteer assigned to the donation that owns this pickup token. */
    public boolean assignedVolunteer(String pickupToken) {
        String me = caller();
        return me != null && pickupToken != null
                && donationRepository.findByPickupToken(pickupToken)
                .map(d -> d.getAssignedVolunteer() != null && me.equals(d.getAssignedVolunteer().getEmail()))
                .orElse(false);
    }

    /** Donor restaurant, assigned volunteer, or an admin may view a donation's proof image. */
    public boolean canViewDonation(Long donationId) {
        if (admin()) return true;
        String me = caller();
        if (me == null || donationId == null) return false;
        return donationRepository.findById(donationId).map(d ->
                me.equals(d.getDonor().getEmail())
                        || (d.getAssignedVolunteer() != null && me.equals(d.getAssignedVolunteer().getEmail()))
        ).orElse(false);
    }
}
