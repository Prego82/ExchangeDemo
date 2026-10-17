package com.exchangedemo.agent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AgentRepository extends JpaRepository<AgentDefinition, Long> {

    List<AgentDefinition> findByStatus(AgentDefinition.Status status);
}
