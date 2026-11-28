package org.emsi.HabitFlowProject.repo;

import org.emsi.HabitFlowProject.entity.Client;
import org.springframework.data.jpa.repository.JpaRepository;


public interface ClientRepo extends JpaRepository<Client,Long> {
}
