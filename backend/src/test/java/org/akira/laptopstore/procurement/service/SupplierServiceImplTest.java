package org.akira.laptopstore.procurement.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import static org.mockito.ArgumentMatchers.any;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ResourceNotFoundException;

import org.akira.laptopstore.procurement.dto.request.CreateSupplierRequest;
import org.akira.laptopstore.procurement.dto.request.UpdateSupplierRequest;
import org.akira.laptopstore.procurement.dto.response.SupplierResponse;
import org.akira.laptopstore.procurement.entity.Supplier;
import org.akira.laptopstore.procurement.mapper.SupplierMapper;
import org.akira.laptopstore.procurement.repository.SupplierRepository;
import org.akira.laptopstore.procurement.service.impl.SupplierServiceImpl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

@ExtendWith(MockitoExtension.class)
public class SupplierServiceImplTest {
    @Mock
    private SupplierRepository supplierRepository;

    @Mock
    private SupplierMapper supplierMapper;

    @InjectMocks
    private SupplierServiceImpl supplierService;

    @Test
    void createSupplier_NameExists_ShouldThrowBusinessException() {
        // Arrange: Chuẩn bị dữ liệu - Giả lập DB báo tên nhà cung cấp đã tồn tại
        CreateSupplierRequest request = new CreateSupplierRequest("Dell", "0123", "dell@mail.com", "US");
        when(supplierRepository.existsByNameIgnoreCase("Dell")).thenReturn(true);

        // Act & Assert: Thực thi và kiểm tra xem có ném ra lỗi như kỳ vọng không
        BusinessException exception = assertThrows(BusinessException.class, () -> {
            supplierService.createSupplier(request);
        });

        assertEquals("SUPPLIER_NAME_EXISTS", exception.getCode());
        // Đảm bảo tuyệt đối KHÔNG được gọi hàm save() xuống DB
        verify(supplierRepository, never()).save(any()); 
    }

    @Test
    void getSupplierById_NotFound_ShouldThrowResourceNotFoundException() {
        // Arrange
        when(supplierRepository.findById(99L)).thenReturn(java.util.Optional.empty());

        // Act & Assert
        assertThrows(ResourceNotFoundException.class, () -> {
            supplierService.getSupplierById(99L);
        });
    }

    @Test
    void updateSupplier_LowercaseStatusWithWhitespace_ShouldNormalizeToUppercase() {
        Supplier existing = Supplier.builder().id(1L).name("Dell").status("INACTIVE").build();
        UpdateSupplierRequest request = new UpdateSupplierRequest("Dell", "0123", "dell@mail.com", "US", "  active  ");
        SupplierResponse expected = SupplierResponse.builder().id(1L).name("Dell").status("ACTIVE").build();

        when(supplierRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(supplierRepository.save(existing)).thenReturn(existing);
        when(supplierMapper.toResponse(existing)).thenReturn(expected);

        SupplierResponse response = supplierService.updateSupplier(1L, request);

        assertEquals("ACTIVE", existing.getStatus());
        assertEquals("ACTIVE", response.getStatus());
        verify(supplierRepository).save(existing);
    }

    @Test
    void updateSupplier_InvalidStatus_ShouldThrowInvalidSupplierStatus() {
        Supplier existing = Supplier.builder().id(1L).name("Dell").status("ACTIVE").build();
        UpdateSupplierRequest request = new UpdateSupplierRequest("Dell", "0123", "dell@mail.com", "US", "PENDING");
        when(supplierRepository.findById(1L)).thenReturn(Optional.of(existing));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                supplierService.updateSupplier(1L, request));

        assertEquals("INVALID_SUPPLIER_STATUS", exception.getCode());
        verify(supplierRepository, never()).save(any());
    }

    @Test
    void toggleSupplierStatus_LowercaseInactive_ShouldNormalizeToUppercase() {
        Supplier existing = Supplier.builder().id(1L).name("Dell").status("ACTIVE").build();
        when(supplierRepository.findById(1L)).thenReturn(Optional.of(existing));

        supplierService.toggleSupplierStatus(1L, " inactive ");

        assertEquals("INACTIVE", existing.getStatus());
        verify(supplierRepository).save(existing);
    }

    @Test
    void toggleSupplierStatus_InvalidOrBlank_ShouldThrowInvalidSupplierStatus() {
        Supplier existing = Supplier.builder().id(1L).name("Dell").status("ACTIVE").build();
        when(supplierRepository.findById(1L)).thenReturn(Optional.of(existing));

        for (String rawStatus : new String[]{null, "", "   ", "ARCHIVED"}) {
            BusinessException exception = assertThrows(BusinessException.class, () ->
                    supplierService.toggleSupplierStatus(1L, rawStatus));
            assertEquals("INVALID_SUPPLIER_STATUS", exception.getCode());
        }
        verify(supplierRepository, never()).save(any());
    }
}
