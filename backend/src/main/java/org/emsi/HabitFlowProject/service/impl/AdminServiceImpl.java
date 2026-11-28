package org.emsi.HabitFlowProject.service.impl;

import org.emsi.HabitFlowProject.entity.Admin;
import org.emsi.HabitFlowProject.repo.AdminRepo;
import org.emsi.HabitFlowProject.service.facade.AdminService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;

/**
 * @author HP
 **/
@Service
public class AdminServiceImpl implements AdminService {
    private final AdminRepo adminRepo;

    public AdminServiceImpl(AdminRepo adminRepo) {
        this.adminRepo = adminRepo;
    }

    @Override
    public Admin getAdminById(Long id) {
        var admin = adminRepo.findById(id).orElseThrow(()-> new EntityNotFoundException("Admin not found with id: "+id));
        return admin;
    }
}
