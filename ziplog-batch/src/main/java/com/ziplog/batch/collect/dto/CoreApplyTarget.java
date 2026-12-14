package com.ziplog.batch.collect.dto;

/**
 * 반영 단위의 최신 SUCCESS job (SDD-003 D18). applied 면 이미 core 에 반영돼 있다
 */
public record CoreApplyTarget(long collectJobId, int loadedCount, boolean applied) {
}
