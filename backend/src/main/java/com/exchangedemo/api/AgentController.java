package com.exchangedemo.api;

import com.exchangedemo.agent.AgentDtos.AgentDecision;
import com.exchangedemo.agent.AgentDtos.AgentRequest;
import com.exchangedemo.agent.AgentDtos.AgentView;
import com.exchangedemo.agent.AgentDtos.StrategyInfo;
import com.exchangedemo.agent.AgentDtos.SymbolMonitor;
import com.exchangedemo.agent.AgentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/agents")
public class AgentController {

    private final AgentService agents;

    public AgentController(AgentService agents) {
        this.agents = agents;
    }

    @GetMapping
    public List<AgentView> list() {
        return agents.list();
    }

    @GetMapping("/strategies")
    public List<StrategyInfo> strategies() {
        return agents.strategies();
    }

    @GetMapping("/decisions")
    public List<AgentDecision> allDecisions(@RequestParam(defaultValue = "100") int limit) {
        return agents.allDecisions(limit);
    }

    @GetMapping("/{id}")
    public AgentView get(@PathVariable Long id) {
        return agents.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AgentView create(@Valid @RequestBody AgentRequest request) {
        return agents.create(request);
    }

    @PutMapping("/{id}")
    public AgentView update(@PathVariable Long id, @Valid @RequestBody AgentRequest request) {
        return agents.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        agents.delete(id);
    }

    @PostMapping("/{id}/start")
    public AgentView start(@PathVariable Long id) {
        return agents.setRunning(id, true);
    }

    @PostMapping("/{id}/stop")
    public AgentView stop(@PathVariable Long id) {
        return agents.setRunning(id, false);
    }

    @GetMapping("/{id}/decisions")
    public List<AgentDecision> decisions(@PathVariable Long id, @RequestParam(defaultValue = "100") int limit) {
        return agents.decisions(id, limit);
    }

    @GetMapping("/{id}/monitor")
    public List<SymbolMonitor> monitor(@PathVariable Long id) {
        return agents.monitor(id);
    }
}
