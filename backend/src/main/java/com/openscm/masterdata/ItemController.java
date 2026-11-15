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
@RequestMapping("/api/masterdata/items")
class ItemController {

    private final ItemMapper itemMapper;

    ItemController(ItemMapper itemMapper) {
        this.itemMapper = itemMapper;
    }

    record CreateItemRequest(
            @NotBlank @Size(max = 20) String itemCode,
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 20) String unitOfMeasure,
            @NotNull PackagingType packagingType,
            Boolean active) {
    }

    record UpdateItemRequest(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 20) String unitOfMeasure,
            @NotNull PackagingType packagingType,
            @NotNull Boolean active) {
    }

    @GetMapping
    List<Item> list(@RequestParam(required = false) String q) {
        String query = q == null ? null : q.trim();
        return itemMapper.findAll(query);
    }

    @GetMapping("/{itemCode}")
    ResponseEntity<Item> get(@PathVariable String itemCode) {
        return ResponseEntity.of(itemMapper.findByCode(itemCode));
    }

    @PostMapping
    ResponseEntity<Item> create(@Valid @RequestBody CreateItemRequest request) {
        String code = request.itemCode().trim();
        if (itemMapper.findByCode(code).isPresent()) {
            throw new DuplicateCodeException(code);
        }
        boolean active = request.active() == null || request.active();
        itemMapper.insert(
                code,
                request.name().trim(),
                request.unitOfMeasure().trim(),
                request.packagingType(),
                active);
        Item created = itemMapper.findByCode(code).orElseThrow();
        return ResponseEntity.created(URI.create("/api/masterdata/items/" + code)).body(created);
    }

    @PutMapping("/{itemCode}")
    ResponseEntity<Item> update(@PathVariable String itemCode, @Valid @RequestBody UpdateItemRequest request) {
        int updated = itemMapper.update(
                itemCode,
                request.name().trim(),
                request.unitOfMeasure().trim(),
                request.packagingType(),
                request.active());
        if (updated == 0) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.of(itemMapper.findByCode(itemCode));
    }
}
