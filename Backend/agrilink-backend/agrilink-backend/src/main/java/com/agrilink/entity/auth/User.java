package com.agrilink.entity.auth;

import com.agrilink.enums.AccountStatus;
import com.agrilink.enums.RoleType;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "users")
public class User {
    @Id
    private String id;

    private String name;

    @Indexed(unique = true)
    private String email;

    @Indexed(unique = true)
    private String mobile;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    private RoleType role;

    @Builder.Default
    private AccountStatus status = AccountStatus.ACTIVE;

    private String farmName;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String aadhaarNumber;
    private String vehicleNumber;

    /** True once the owner has entered an OTP sent to them. */
    private boolean emailVerified;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}
