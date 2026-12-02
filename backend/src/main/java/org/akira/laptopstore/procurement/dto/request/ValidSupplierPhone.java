package org.akira.laptopstore.procurement.dto.request;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target(FIELD)
@Retention(RUNTIME)
@Constraint(validatedBy = {})
@Size(max = 20)
@Pattern(regexp = "^(?: *| *\\+?\\d(?:[ .-]*\\d){7,14} *)$")
@ReportAsSingleViolation
public @interface ValidSupplierPhone {
    String message() default "Số điện thoại cần có 8–15 chữ số, tối đa 20 ký tự kể cả dấu phân cách.";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
