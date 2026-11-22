package org.se.mealbridge.controller;

import jakarta.validation.Valid;
import org.se.mealbridge.dto.VolunteerDto;
import org.se.mealbridge.services.VolunteerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/volunteer")
public class VolunteerController {

    @Autowired
    private VolunteerService volunteerService;

    // /api/volunteer/register
    @PostMapping("/register")
    public VolunteerDto registerVolunteer(@Valid @RequestBody VolunteerDto volunteerDto) {
        return volunteerService.saveVolunteer(volunteerDto);
    }

    // /api/volunteer/update/{id}
    @PreAuthorize("@access.volunteer(#id)")
    @PutMapping("/update/{id}")
    public VolunteerDto updateVolunteer(@RequestBody VolunteerDto volunteerDto, @PathVariable Long id){
        return volunteerService.updateVolunteer(volunteerDto,id);
    }

    // /api/volunteer/update/password/{id}?oldPassword=old&newPassword=new
    @PreAuthorize("@access.volunteer(#id)")
    @PostMapping("/update/password/{id}")
    public boolean changePassword(@PathVariable Long id, @RequestParam String oldPassword, @RequestParam String newPassword){
        return volunteerService.changePassword(id, oldPassword, newPassword);
    }

    // /api/volunteer/details/{id}
    @PreAuthorize("@access.volunteerOrAdmin(#id)")
    @GetMapping("/details/{id}")
    public VolunteerDto getVolunteer(@PathVariable Long id){
        return volunteerService.getVolunteer(id);
    }








}
