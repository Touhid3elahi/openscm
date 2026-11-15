package com.openscm.masterdata;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/masterdata/plants")
class PlantController {

    private final PlantMapper plantMapper;

    PlantController(PlantMapper plantMapper) {
        this.plantMapper = plantMapper;
    }

    record CreatePlantRequest(
            @NotBlank @Size(max = 20) String plantCode,
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 500) String address,
            Boolean active) {
    }

    record UpdatePlantRequest(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 500) String address,
            @NotNull Boolean active) {
    }

    @GetMapping
    List<Plant> list(@RequestParam(required = false) String q) {
        String query = q == null ? null : q.trim();
        return plantMapper.findAll(query);
    }

    @GetMapping("/{plantCode}")
    ResponseEntity<Plant> get(@PathVariable String plantCode) {
        return ResponseEntity.of(plantMapper.findByCode(plantCode));
    }

    @PostMapping
    ResponseEntity<Plant> create(@Valid @RequestBody CreatePlantRequest request) {
        String code = request.plantCode().trim();
        if (plantMapper.findByCode(code).isPresent()) {
            throw new DuplicateCodeException(code);
        }
        boolean active = request.active() == null || request.active();
        plantMapper.insert(
                code,
                request.name().trim(),
                request.address().trim(),
                active);
        Plant created = plantMapper.findByCode(code).orElseThrow();
        return ResponseEntity.created(URI.create("/api/masterdata/plants/" + code)).body(created);
    }

    @PutMapping("/{plantCode}")
    ResponseEntity<Plant> update(@PathVariable String plantCode, @Valid @RequestBody UpdatePlantRequest request) {
        int updated = plantMapper.update(
                plantCode,
                request.name().trim(),
                request.address().trim(),
                request.active());
        if (updated == 0) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.of(plantMapper.findByCode(plantCode));
    }
}
