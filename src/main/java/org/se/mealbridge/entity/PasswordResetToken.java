package org.se.mealbridge.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class PasswordResetToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String token;

    private LocalDateTime expiryDate;

    private String userType;

    private String email;

    public PasswordResetToken(String token, String userType, String email) {
        this.token = token;
        this.userType = userType;
        this.email = email;
        this.expiryDate = LocalDateTime.now().plusMinutes(15);
    }

    public boolean isExpired() {
        return this.expiryDate == null || LocalDateTime.now().isAfter(this.expiryDate);
    }
}
