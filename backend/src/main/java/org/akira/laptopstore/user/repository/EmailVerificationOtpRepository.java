package org.akira.laptopstore.user.repository;

import org.akira.laptopstore.user.entity.EmailVerificationOtp;
import org.akira.laptopstore.user.entity.EmailVerificationPurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface EmailVerificationOtpRepository extends JpaRepository<EmailVerificationOtp, Long> {

    Optional<EmailVerificationOtp> findByUserIdAndPurpose(Long userId, EmailVerificationPurpose purpose);
}
