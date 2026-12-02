package org.akira.laptopstore.user.service;

import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.user.dto.AddressResponse;
import org.akira.laptopstore.user.dto.CreateAddressRequest;
import org.akira.laptopstore.user.dto.UpdateAddressRequest;
import org.akira.laptopstore.user.entity.Address;
import org.akira.laptopstore.user.repository.AddressRepository;
import org.akira.laptopstore.user.repository.UserRepository;
import org.akira.laptopstore.user.service.impl.AddressServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AddressServiceImplTest {

    @Mock
    private AddressRepository addressRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AddressServiceImpl addressService;

    private Address sampleAddress;

    @BeforeEach
    void setUp() {
        sampleAddress = Address.builder()
                .id(1L)
                .userId(10L)
                .recipientName("Nguyen Van A")
                .phone("0987654321")
                .street("123 Nguyen Trai")
                .ward("Phuong 2")
                .district("Quan 5")
                .city("TP Ho Chi Minh")
                .postalCode("700000")
                .isDefault(true)
                .build();
    }

    @Test
    @DisplayName("getUserAddresses: Should return addresses list for user")
    void getUserAddresses_shouldReturnList() {
        when(addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(10L))
                .thenReturn(List.of(sampleAddress));

        List<AddressResponse> responses = addressService.getUserAddresses(10L);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getRecipientName()).isEqualTo("Nguyen Van A");
        assertThat(responses.get(0).getCity()).isEqualTo("TP Ho Chi Minh");
    }

    @Test
    @DisplayName("getAddressById: Should return address when found")
    void getAddressById_whenFound_shouldReturnAddress() {
        when(addressRepository.findByIdAndUserId(1L, 10L)).thenReturn(Optional.of(sampleAddress));

        AddressResponse response = addressService.getAddressById(10L, 1L);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(1L);
        assertThat(response.getRecipientName()).isEqualTo("Nguyen Van A");
    }

    @Test
    @DisplayName("getAddressById: Should throw ResourceNotFoundException when address not found")
    void getAddressById_whenNotFound_shouldThrowException() {
        when(addressRepository.findByIdAndUserId(99L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> addressService.getAddressById(10L, 99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Address not found");
    }

    @Test
    @DisplayName("createAddress: Should save and return created address")
    void createAddress_shouldSaveAndReturn() {
        CreateAddressRequest request = new CreateAddressRequest();
        request.setRecipientName("Le Thi B");
        request.setPhone("0901234567");
        request.setStreet("456 Le Loi");
        request.setCity("Ha Noi");
        request.setIsDefault(false);

        when(userRepository.lockForAddressWrite(10L)).thenReturn(Optional.of(10L));
        when(addressRepository.save(any(Address.class))).thenAnswer(invocation -> {
            Address a = invocation.getArgument(0);
            a.setId(2L);
            return a;
        });

        AddressResponse response = addressService.createAddress(10L, request);

        assertThat(response).isNotNull();
        assertThat(response.getRecipientName()).isEqualTo("Le Thi B");
        assertThat(response.getCity()).isEqualTo("Ha Noi");
        verify(addressRepository).save(any(Address.class));
    }

    @Test
    @DisplayName("updateAddress: cập nhật thông tin địa chỉ và đặt mặc định mới sẽ bỏ mặc định cũ")
    void updateAddress_whenSwitchingToDefault_updatesFieldsAndResetsOldDefault() {
        Address secondaryAddress = Address.builder()
                .id(2L)
                .userId(10L)
                .recipientName("Old Name")
                .phone("0900000000")
                .street("Old Street")
                .city("Da Nang")
                .isDefault(false)
                .build();

        UpdateAddressRequest request = new UpdateAddressRequest();
        request.setRecipientName("  Tran Van C  ");
        request.setPhone(" 0911222333 ");
        request.setStreet(" 789 Vo Van Tan ");
        request.setWard(" Phuong 6 ");
        request.setDistrict(" Quan 3 ");
        request.setCity(" TP Ho Chi Minh ");
        request.setPostalCode(" 700001 ");
        request.setIsDefault(true);

        when(userRepository.lockForAddressWrite(10L)).thenReturn(Optional.of(10L));
        when(addressRepository.findByIdAndUserId(2L, 10L)).thenReturn(Optional.of(secondaryAddress));
        when(addressRepository.findByUserIdAndIsDefaultTrue(10L)).thenReturn(Optional.of(sampleAddress));
        when(addressRepository.save(any(Address.class))).thenAnswer(inv -> inv.getArgument(0));

        AddressResponse response = addressService.updateAddress(10L, 2L, request);

        assertThat(response.getRecipientName()).isEqualTo("Tran Van C");
        assertThat(response.getPhone()).isEqualTo("0911222333");
        assertThat(response.getStreet()).isEqualTo("789 Vo Van Tan");
        assertThat(response.getWard()).isEqualTo("Phuong 6");
        assertThat(response.getDistrict()).isEqualTo("Quan 3");
        assertThat(response.getCity()).isEqualTo("TP Ho Chi Minh");
        assertThat(response.getIsDefault()).isTrue();
        assertThat(sampleAddress.getIsDefault()).isFalse();

        var writes = inOrder(userRepository, addressRepository);
        writes.verify(userRepository).lockForAddressWrite(10L);
        writes.verify(addressRepository).findByIdAndUserId(2L, 10L);
        writes.verify(addressRepository).saveAndFlush(sampleAddress);
        writes.verify(addressRepository).save(secondaryAddress);
    }

    @Test
    @DisplayName("updateAddress: địa chỉ không tồn tại hoặc không thuộc user trả ResourceNotFoundException")
    void updateAddress_whenNotFound_shouldThrowException() {
        UpdateAddressRequest request = new UpdateAddressRequest();
        request.setRecipientName("Tran Van C");
        request.setPhone("0911222333");
        request.setStreet("789 Vo Van Tan");
        request.setCity("TP Ho Chi Minh");

        when(userRepository.lockForAddressWrite(10L)).thenReturn(Optional.of(10L));
        when(addressRepository.findByIdAndUserId(99L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> addressService.updateAddress(10L, 99L, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("deleteAddress: Should delete address when exists")
    void deleteAddress_whenExists_shouldDelete() {
        when(userRepository.lockForAddressWrite(10L)).thenReturn(Optional.of(10L));
        when(addressRepository.findByIdAndUserId(1L, 10L)).thenReturn(Optional.of(sampleAddress));

        addressService.deleteAddress(10L, 1L);

        verify(addressRepository).delete(sampleAddress);
    }
}
