package com.agrilink.controller.farmer;

import com.agrilink.entity.auth.User;
import com.agrilink.entity.farmer.Farm;
import com.agrilink.exception.ResourceNotFoundException;
import com.agrilink.repository.FarmRepository;
import com.agrilink.repository.UserRepository;
import com.agrilink.response.ApiResponse;
import com.agrilink.security.Access;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.function.Consumer;

/** The signed-in farmer's own farm. */
@RestController
@RequestMapping("/farmer/farm")
@RequiredArgsConstructor
@PreAuthorize("hasRole('FARMER')")
public class FarmController {

    private final FarmRepository farmRepository;
    private final UserRepository userRepository;

    public record FarmDetails(String farmName, String farmType, String description, String state, String district,
                              String village, String completeAddress, String pincode, String contact,
                              String workingHours) {}

    @GetMapping
    public ResponseEntity<ApiResponse<Farm>> get() {
        return ResponseEntity.ok(ApiResponse.success("Farm fetched successfully", myFarm()));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<Farm>> update(@RequestBody FarmDetails details) {
        Farm farm = myFarm();
        set(details.farmName(), farm::setFarmName);
        set(details.farmType(), farm::setFarmType);
        set(details.description(), farm::setDescription);
        set(details.state(), farm::setState);
        set(details.district(), farm::setDistrict);
        set(details.village(), farm::setVillage);
        set(details.completeAddress(), farm::setCompleteAddress);
        set(details.pincode(), farm::setPincode);
        set(details.contact(), farm::setContact);
        set(details.workingHours(), farm::setWorkingHours);
        return ResponseEntity.ok(ApiResponse.success("Farm details saved", farmRepository.save(farm)));
    }

    private static void set(String value, Consumer<String> field) {
        if (value != null) {
            field.accept(value.trim());
        }
    }

    /** The stored farm, or a blank one for a farmer who has not saved any details yet. */
    private Farm myFarm() {
        String farmerId = Access.currentId();
        return farmRepository.findByFarmerId(farmerId).orElseGet(() -> {
            User farmer = userRepository.findById(farmerId)
                    .orElseThrow(() -> new ResourceNotFoundException("Farmer not found"));
            return Farm.builder().farmerId(farmerId).farmName(farmer.getFarmName()).contact(farmer.getMobile()).build();
        });
    }
}
