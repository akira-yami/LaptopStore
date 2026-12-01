package org.akira.laptopstore.common.validation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class VietnamPhoneValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "0901234567",
            "0352060306",
            "0581234567",
            "0771234567",
            "0868123456",
            "+84901234567",
            "84901234567",
            "090 123 4567",
            "090-123-4567",
            "090.123.4567",
            "  +84 901 234 567  "
    })
    @DisplayName("Chấp nhận số điện thoại di động Việt Nam hợp lệ (đầu số 03/05/07/08/09 hoặc +84/84)")
    void isValid_validVietnamMobileNumbers_returnsTrue(String phone) {
        assertThat(VietnamPhoneValidator.isValid(phone)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0123456789",
            "0201234567",
            "0000000000",
            "090123456",
            "09012345678",
            "1234567890",
            "abc1234567",
            "090123456a",
            "++84901234567",
            "+840901234567",
            "+84123456789"
    })
    @DisplayName("Từ chối số điện thoại sai đầu số, sai độ dài hoặc chứa ký tự không hợp lệ")
    void isValid_invalidPhoneNumbers_returnsFalse(String phone) {
        assertThat(VietnamPhoneValidator.isValid(phone)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"+84901234567", "84901234567", "090 123 4567", "090-123.4567"})
    @DisplayName("normalize chuẩn hóa số điện thoại về dạng 10 chữ số bắt đầu bằng 0")
    void normalize_convertsToCanonicalTenDigitFormat(String raw) {
        assertThat(VietnamPhoneValidator.normalize(raw)).isEqualTo("0901234567");
    }
}
