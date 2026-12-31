package com.agrilink.controller.customer;

import com.agrilink.security.Access;
import com.agrilink.entity.customer.Address;
import com.agrilink.repository.AddressRepository;
import com.agrilink.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/customer/addresses")
@RequiredArgsConstructor
public class AddressController {

    private final AddressRepository addressRepository;

    @GetMapping
    public ResponseEntity<ApiResponse<List<Address>>> getAddresses() {
        String uid = Access.currentId();
        List<Address> addresses = addressRepository.findByUserId(uid);
        return ResponseEntity.ok(ApiResponse.success("Addresses retrieved successfully", addresses));
    }

    @GetMapping("/{userId}")
    public ResponseEntity<ApiResponse<List<Address>>> getAddressesByUser(@PathVariable String userId) {
        Access.requireOwner(userId);
        List<Address> addresses = addressRepository.findByUserId(userId);
        return ResponseEntity.ok(ApiResponse.success("Addresses retrieved successfully", addresses));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Address>> createAddress(@RequestBody Address address) {
        String uid = Access.currentId();
        address.setId(null); // a client-chosen id would overwrite that record
        address.setUserId(uid);
        List<Address> existing = addressRepository.findByUserId(uid);
        if (existing.isEmpty()) {
            address.setDefault(true);
        }
        if (address.isDefault()) {
            clearDefault(existing);
        }
        Address saved = addressRepository.save(address);
        return ResponseEntity.ok(ApiResponse.success("Address created successfully", saved));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Address>> updateAddress(@PathVariable String id, @RequestBody Address address) {
        Address existing = addressRepository.findById(id).orElseThrow(() -> new RuntimeException("Address not found"));
        Access.requireOwner(existing.getUserId());
        existing.setName(address.getName());
        existing.setHouseNo(address.getHouseNo());
        existing.setStreet(address.getStreet());
        existing.setLandmark(address.getLandmark());
        existing.setCity(address.getCity());
        existing.setState(address.getState());
        existing.setPincode(address.getPincode());
        existing.setDefault(address.isDefault());
        if (address.isDefault()) {
            clearDefault(addressRepository.findByUserId(existing.getUserId()).stream()
                    .filter(other -> !other.getId().equals(id))
                    .toList());
        }
        Address updated = addressRepository.save(existing);
        return ResponseEntity.ok(ApiResponse.success("Address updated successfully", updated));
    }

    private void clearDefault(List<Address> others) {
        for (Address other : others) {
            if (other.isDefault()) {
                other.setDefault(false);
                addressRepository.save(other);
            }
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<String>> deleteAddress(@PathVariable String id) {
        addressRepository.findById(id).ifPresent(existing -> {
            Access.requireOwner(existing.getUserId());
            addressRepository.deleteById(id);
        });
        return ResponseEntity.ok(ApiResponse.success("Address deleted successfully", id));
    }

    @PutMapping("/{id}/default")
    public ResponseEntity<ApiResponse<Address>> setDefaultAddress(@PathVariable String id) {
        String uid = Access.currentId();
        List<Address> addresses = addressRepository.findByUserId(uid);
        Address target = null;
        for (Address addr : addresses) {
            if (addr.getId().equals(id)) {
                addr.setDefault(true);
                target = addr;
            } else {
                addr.setDefault(false);
            }
        }
        if (target != null) {
            addressRepository.saveAll(addresses);
            return ResponseEntity.ok(ApiResponse.success("Default address updated", target));
        }
        throw new RuntimeException("Address not found");
    }
}
