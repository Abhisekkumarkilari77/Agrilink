package com.agrilink.controller.customer;

import com.agrilink.response.ApiResponse;
import com.agrilink.entity.auth.User;
import com.agrilink.exception.BadRequestException;
import com.agrilink.exception.ResourceNotFoundException;
import com.agrilink.repository.UserRepository;
import com.agrilink.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/customer/profile")
@RequiredArgsConstructor
public class CustomerProfileController {

    private final UserRepository userRepository;

    /** Only these two fields can be changed here; email and role never can. */
    @Data
    public static class ProfileRequest {
        @NotBlank(message = "Name is required")
        @Size(max = 80)
        private String name;

        @NotBlank(message = "Mobile number is required")
        @Pattern(regexp = "[0-9]{10}", message = "Enter a 10 digit mobile number")
        private String mobile;
    }

    private User me() {
        return userRepository.findById(Access.currentId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<User>> profile() {
        return ResponseEntity.ok(ApiResponse.success("Profile fetched successfully", me()));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<User>> update(@Valid @RequestBody ProfileRequest request) {
        User user = me();
        if (!request.getMobile().equals(user.getMobile()) && userRepository.existsByMobile(request.getMobile())) {
            throw new BadRequestException("Another account already uses this mobile number.");
        }
        user.setName(request.getName().trim());
        user.setMobile(request.getMobile());
        return ResponseEntity.ok(ApiResponse.success("Profile updated", userRepository.save(user)));
    }
}
