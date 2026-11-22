package org.se.mealbridge.controller;

import org.se.mealbridge.dto.DonationsDto;
import org.se.mealbridge.repository.DonationRepository;
import org.se.mealbridge.services.DonationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/donations")
public class DonationController {

    @Autowired
    private DonationService donationService;

    // /api/donations
    @PreAuthorize("@access.restaurant(#dto.restaurantId)")
    @PostMapping
    public DonationsDto postDonation(@RequestBody DonationsDto dto) {

        return donationService.createDonation(dto);
    }

    // /api/donations/feed
    @GetMapping("/feed")
    public List<DonationsDto> getFeed(){
        return donationService.getAllAvailableDonations();
    }

    // /api/donations/feed/restaurent/{id}
    @PreAuthorize("@access.restaurantOrAdmin(#id)")
    @GetMapping("/feed/restaurent/{id}")
    public List<DonationsDto> getFeedByRestaurantId(@PathVariable Long id){
        return donationService.getAllDonationsByRestaurantId(id);
    }

    // /api/donations/feed/history/restaurant/{id}
    @PreAuthorize("@access.restaurantOrAdmin(#id)")
    @GetMapping("/feed/history/restaurant/{id}")
    public List<DonationsDto> getDonationHistory(@PathVariable Long id){
        return donationService.getDonationHistoryByRestaurentId(id);
    }

    // /api/donations/feed/volunteer/{id}
    @PreAuthorize("@access.volunteerOrAdmin(#id)")
    @GetMapping("/feed/volunteer/{id}")
    public List<DonationsDto> getFeedByVolunteerId(@PathVariable Long id){
        return donationService.getAllDonationsByVolunteerId(id);
    }

    // /api/donations/feed/finish/volunteer/{id}
    @PreAuthorize("@access.volunteerOrAdmin(#id)")
    @GetMapping("/feed/finish/volunteer/{id}")
    public List<DonationsDto> getFinishedFeedByVolunteerId(@PathVariable Long id){
        return donationService.getAllFinishedDonationsByVolunteerId(id);
    }

    // /api/donations/{donation id}/claim?vId=id  vId = volunteerid
    @PreAuthorize("@access.volunteer(#vId)")
    @PutMapping("/{donationId}/claim")
    public String claimDonation(
            @PathVariable Long donationId,
            @RequestParam Long vId){

        return donationService.claimDonation(donationId, vId);
    }

    // /api/donations/{restaurantId}/verify-pickup?token=token
    @PreAuthorize("@access.restaurant(#id)")
    @PutMapping("{id}/verify-pickup")
    public boolean verifyPickup(@PathVariable Long id, @RequestParam String token){

        return donationService.verifyPickup(token, id);
    }

    // /api/donations/distribute
    @PreAuthorize("@access.assignedVolunteer(#token)")
    @PostMapping ("/distribute")
    public boolean submitProof(
            @RequestParam("token") String token,
            @RequestParam("photo") MultipartFile photo
            ){
        return donationService.submitDistributionProof(token, photo);
    }

    // /api/donations/distribute/withoutphoto?token=token
    @PreAuthorize("@access.assignedVolunteer(#token)")
    @PostMapping ("/distribute/withoutphoto")
    public boolean submitProof(@RequestParam("token") String token){
        return donationService.confirmDistribution(token);
    }

    // /api/donations/{id}/image
    @PreAuthorize("@access.canViewDonation(#id)")
    @GetMapping("/{id}/image")
    public ResponseEntity<Resource> sendImageToRestaurant(@PathVariable Long id){
        return donationService.sendImage(id);
    }



}
