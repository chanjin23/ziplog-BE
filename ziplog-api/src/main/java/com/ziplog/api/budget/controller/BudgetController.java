package com.ziplog.api.budget.controller;

import com.ziplog.api.budget.dto.BudgetRecommendationResponseDto;
import com.ziplog.api.budget.dto.BudgetSearchRequestDto;
import com.ziplog.api.budget.service.BudgetService;
import com.ziplog.api.common.dto.FilterRequestDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/budget-recommendations")
public class BudgetController {

    private final BudgetService budgetService;

    // 예산으로 동 찾기 (4.12)
    @GetMapping
    public ResponseEntity<BudgetRecommendationResponseDto> getRecommendations(
            @ModelAttribute FilterRequestDto filter,
            @ModelAttribute BudgetSearchRequestDto budget) {

        return ResponseEntity.ok(budgetService.getRecommendations(filter, budget));
    }
}
