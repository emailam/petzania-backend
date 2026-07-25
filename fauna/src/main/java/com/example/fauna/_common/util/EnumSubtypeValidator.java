package com.example.fauna._common.util;

import com.example.fauna._common.annotation.ValidEnum;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Companion to {@link EnumValidator}: validates {@link ValidEnum} on Java {@link Enum} fields
 * (e.g. {@code Gender}), after binding from JSON.
 */
public class EnumSubtypeValidator implements ConstraintValidator<ValidEnum, Enum<?>> {

    private Class<? extends Enum<?>> enumClass;

    @Override
    public void initialize(ValidEnum constraintAnnotation) {
        this.enumClass = constraintAnnotation.enumClass();
    }

    @Override
    public boolean isValid(Enum<?> value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        boolean ok = enumClass.equals(value.getDeclaringClass());
        if (!ok) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                    "Invalid enum type. Expected: " + enumClass.getSimpleName()
            ).addConstraintViolation();
        }
        return ok;
    }
}
