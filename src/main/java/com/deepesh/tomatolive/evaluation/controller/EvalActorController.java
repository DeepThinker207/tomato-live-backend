package com.deepesh.tomatolive.evaluation.controller;

import com.deepesh.tomatolive.evaluation.dto.EvalActorsRequest;
import com.deepesh.tomatolive.evaluation.dto.EvalActorsResponse;
import com.deepesh.tomatolive.evaluation.service.EvalActorService;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/eval")
@Validated
public class EvalActorController {

    private final EvalActorService evalActorService;

    public EvalActorController(EvalActorService evalActorService) {
        this.evalActorService = evalActorService;
    }

    @PostMapping("/actors")
    public EvalActorsResponse createActors(@Valid @RequestBody EvalActorsRequest request) {
        return evalActorService.createActors(request);
    }
}
