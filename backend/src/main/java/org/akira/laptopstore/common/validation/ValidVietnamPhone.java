package org.akira.laptopstore.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy = VietnamPhoneValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidVietnamPhone {

    String message() default "Số điện thoại không hợp lệ (dùng 10 số Việt Nam đầu 03, 05, 07, 08, 09 hoặc +84)";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
