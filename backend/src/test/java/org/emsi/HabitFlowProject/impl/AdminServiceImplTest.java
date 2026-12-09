package org.emsi.HabitFlowProject.service.impl;

import jakarta.persistence.EntityNotFoundException;
import org.emsi.HabitFlowProject.entity.Admin;
import org.emsi.HabitFlowProject.repo.AdminRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminServiceImplTest {

    @Mock
    private AdminRepo adminRepo;

    @InjectMocks
    private AdminClientServiceImpl service;

    @Test
    void getAdminById_existing_returnsIt() {
        Admin admin = Admin.builder().id(1L).email("admin@emsi.ma").build();
        when(adminRepo.findById(1L)).thenReturn(Optional.of(admin));

        assertThat(service.getAdminById(1L)).isSameAs(admin);
    }

    @Test
    void getAdminById_missing_throwsEntityNotFoundWithId() {
        when(adminRepo.findById(42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAdminById(42L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Admin not found with id: 42");
    }
}
