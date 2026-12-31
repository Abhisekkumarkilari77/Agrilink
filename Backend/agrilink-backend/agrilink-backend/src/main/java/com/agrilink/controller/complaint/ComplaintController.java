package com.agrilink.controller.complaint;

import com.agrilink.entity.complaint.Complaint;
import com.agrilink.exception.BadRequestException;
import com.agrilink.repository.ComplaintRepository;
import com.agrilink.response.ApiResponse;
import com.agrilink.security.Access;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

/** Problems raised by customers, farmers and delivery partners for the admins to resolve. */
@RestController
@RequestMapping("/complaints")
@RequiredArgsConstructor
public class ComplaintController {

    private final ComplaintRepository complaintRepository;

    public record NewComplaint(String title, String detail, String orderId) {}

    @PostMapping
    public ResponseEntity<ApiResponse<Complaint>> raise(@RequestBody NewComplaint request) {
        if (isBlank(request.title()) || isBlank(request.detail())
                || request.title().length() > 200 || request.detail().length() > 2000) {
            throw new BadRequestException("Enter a short title and describe the problem.");
        }
        Complaint complaint = Complaint.builder()
                .type(Access.currentRole().name())
                .userId(Access.currentId())
                .title(request.title().trim())
                .detail(request.detail().trim())
                .orderId(request.orderId())
                .createdAt(Instant.now())
                .build();
        return ResponseEntity.ok(ApiResponse.success("Your complaint was sent to the admins", complaintRepository.save(complaint)));
    }

    @GetMapping("/mine")
    public ResponseEntity<ApiResponse<List<Complaint>>> mine() {
        return ResponseEntity.ok(ApiResponse.success("Complaints fetched successfully",
                complaintRepository.findByUserId(Access.currentId())));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
