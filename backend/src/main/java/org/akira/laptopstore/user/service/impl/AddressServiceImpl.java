package org.akira.laptopstore.user.service.impl;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.user.dto.AddressResponse;
import org.akira.laptopstore.user.dto.CreateAddressRequest;
import org.akira.laptopstore.user.dto.UpdateAddressRequest;
import org.akira.laptopstore.user.entity.Address;
import org.akira.laptopstore.user.repository.AddressRepository;
import org.akira.laptopstore.user.repository.UserRepository;
import org.akira.laptopstore.user.service.AddressService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AddressServiceImpl implements AddressService {

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public List<AddressResponse> getUserAddresses(Long userId) {
        return addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public AddressResponse getAddressById(Long userId, Long addressId) {
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found or does not belong to user"));
        return toResponse(address);
    }

    @Override
    @Transactional
    public AddressResponse createAddress(Long userId, CreateAddressRequest request) {
        if (!org.akira.laptopstore.common.validation.VietnamPhoneValidator.isValid(request.getPhone())) {
            throw new org.akira.laptopstore.exception.ValidationException("Số điện thoại không hợp lệ (dùng 10 số Việt Nam đầu 03, 05, 07, 08, 09 hoặc +84)");
        }

        lockAddressWrites(userId);
        boolean isDefault = Boolean.TRUE.equals(request.getIsDefault());
        if (isDefault) {
            resetDefaultAddress(userId);
        }

        Address address = Address.builder()
                .userId(userId)
                .recipientName(request.getRecipientName().trim())
                .phone(org.akira.laptopstore.common.validation.VietnamPhoneValidator.normalize(request.getPhone()))
                .ward(request.getWard() != null ? request.getWard().trim() : null)
                .district(request.getDistrict() != null ? request.getDistrict().trim() : null)
                .city(request.getCity().trim())
                .street(request.getStreet().trim())
                .postalCode(request.getPostalCode() != null ? request.getPostalCode().trim() : null)
                .isDefault(isDefault)
                .build();

        Address saved = addressRepository.save(address);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public AddressResponse updateAddress(Long userId, Long addressId, UpdateAddressRequest request) {
        lockAddressWrites(userId);
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found or does not belong to user"));

        if (Boolean.TRUE.equals(request.getIsDefault()) && !Boolean.TRUE.equals(address.getIsDefault())) {
            resetDefaultAddress(userId);
            address.setIsDefault(true);
        } else if (request.getIsDefault() != null) {
            address.setIsDefault(request.getIsDefault());
        }

        if (!org.akira.laptopstore.common.validation.VietnamPhoneValidator.isValid(request.getPhone())) {
            throw new org.akira.laptopstore.exception.ValidationException("Số điện thoại không hợp lệ (dùng 10 số Việt Nam đầu 03, 05, 07, 08, 09 hoặc +84)");
        }

        address.setRecipientName(request.getRecipientName().trim());
        address.setPhone(org.akira.laptopstore.common.validation.VietnamPhoneValidator.normalize(request.getPhone()));
        address.setWard(request.getWard() != null ? request.getWard().trim() : null);
        address.setDistrict(request.getDistrict() != null ? request.getDistrict().trim() : null);
        address.setCity(request.getCity().trim());
        address.setStreet(request.getStreet().trim());
        address.setPostalCode(request.getPostalCode() != null ? request.getPostalCode().trim() : null);

        Address updated = addressRepository.save(address);
        return toResponse(updated);
    }

    @Override
    @Transactional
    public void deleteAddress(Long userId, Long addressId) {
        lockAddressWrites(userId);
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found or does not belong to user"));
        addressRepository.delete(address);
    }

    private void lockAddressWrites(Long userId) {
        userRepository.lockForAddressWrite(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private void resetDefaultAddress(Long userId) {
        addressRepository.findByUserIdAndIsDefaultTrue(userId).ifPresent(address -> {
            address.setIsDefault(false);
            // The partial unique index checks each write before the new default is saved.
            addressRepository.saveAndFlush(address);
        });
    }

    private AddressResponse toResponse(Address address) {
        return AddressResponse.builder()
                .id(address.getId())
                .userId(address.getUserId())
                .recipientName(address.getRecipientName())
                .phone(address.getPhone())
                .ward(address.getWard())
                .district(address.getDistrict())
                .city(address.getCity())
                .street(address.getStreet())
                .postalCode(address.getPostalCode())
                .isDefault(address.getIsDefault())
                .createdAt(address.getCreatedAt())
                .build();
    }
}
