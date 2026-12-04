package com.example.shelter.controller;

import com.example.shelter.model.AdoptionApplication;
import com.example.shelter.model.Animal;
import com.example.shelter.model.AnimalHandoverRecord;
import com.example.shelter.model.ApplicationStatus;
import com.example.shelter.model.HandoverStatus;
import com.example.shelter.service.AdoptionApplicationService;
import com.example.shelter.service.AnimalHandoverRecordService;
import com.example.shelter.service.AnimalService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/operations")
@PreAuthorize("hasRole('ADMIN')")
public class BusinessOperationsController {

    private final AnimalService animalService;
    private final AdoptionApplicationService applicationService;
    private final AnimalHandoverRecordService handoverService;

    public BusinessOperationsController(AnimalService animalService,
                                        AdoptionApplicationService applicationService,
                                        AnimalHandoverRecordService handoverService) {
        this.animalService = animalService;
        this.applicationService = applicationService;
        this.handoverService = handoverService;
    }

    @PostMapping("/animals/{animalId}/place/{enclosureId}")
    public Map<String, Object> place(@PathVariable Long animalId,
                                     @PathVariable Long enclosureId) {
        Animal patch = new Animal();
        patch.setEnclosureId(enclosureId);

        Animal animal = animalService.update(animalId, patch);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("message", "Животное размещено в вольере");
        response.put("id", animal.getId());
        response.put("relatedId", animal.getEnclosureId());
        return response;
    }

    @PostMapping("/applications/{applicationId}/approve")
    public AdoptionApplication approve(@PathVariable Long applicationId) {
        AdoptionApplication patch = new AdoptionApplication();
        patch.setStatus(ApplicationStatus.APPROVED);
        return applicationService.update(applicationId, patch);
    }

    @PostMapping("/applications/{applicationId}/reject")
    public AdoptionApplication reject(@PathVariable Long applicationId) {
        AdoptionApplication patch = new AdoptionApplication();
        patch.setStatus(ApplicationStatus.REJECTED);
        return applicationService.update(applicationId, patch);
    }

    @PostMapping("/applications/{applicationId}/prepare-handover")
    @ResponseStatus(HttpStatus.CREATED)
    public AnimalHandoverRecord prepare(@PathVariable Long applicationId) {
        AnimalHandoverRecord record = new AnimalHandoverRecord();
        record.setApplicationId(applicationId);
        return handoverService.create(record);
    }

    @PostMapping("/handovers/{handoverId}/confirm")
    public AnimalHandoverRecord confirm(@PathVariable Long handoverId) {
        AnimalHandoverRecord patch = new AnimalHandoverRecord();
        patch.setStatus(HandoverStatus.CONFIRMED);
        return handoverService.update(handoverId, patch);
    }
}
