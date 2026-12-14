package com.ziplog.api.meta.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

import com.ziplog.api.common.code.SizeBand;
import com.ziplog.api.meta.dto.MetaResponseDto;
import com.ziplog.api.support.IntegrationTestSupport;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
@Sql(scripts = "/sql/cleanup.sql")
@Sql(scripts = "/sql/cleanup.sql", executionPhase = AFTER_TEST_METHOD)
class MetaServiceTest extends IntegrationTestSupport {

    @Autowired
    private MetaService metaService;

    @Test
    @Sql(scripts = "/sql/dong-search.sql")
    @DisplayName("설정값·기준일 조회 : 성공 - 기준일은 core 반영 최신 시각의 KST 날짜, 집계 마지막 달은 그 전달")
    void getMeta_success() {
        // when
        MetaResponseDto meta = metaService.getMeta();

        // then
        assertThat(meta.getDataDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(meta.getPeriodEndYm()).isEqualTo(YearMonth.of(2026, 11));
        assertThat(meta.getTrendMonths()).isEqualTo(24);
        assertThat(meta.getHouseTypes()).extracting("code").containsExactly("apt", "villa", "officetel");
        assertThat(meta.getContractTypes()).extracting("code", "label")
                .containsExactly(tuple("new", "신규"), tuple("renewal", "갱신"));
        assertThat(meta.getJeonseRatioLevels()).extracting("code").containsExactly("normal", "caution", "high");
        assertThat(meta.getRatioBases()).extracting("code", "label")
                .containsExactly(tuple("building", "건물 기준"), tuple("dong", "동 평균 기준"));
        assertThat(meta.getSizeBands()).extracting("code")
                .containsExactly(SizeBand.R1, SizeBand.R15, SizeBand.R2, SizeBand.R3);
        assertThat(meta.getMinSample()).isEqualTo(5);
    }

    @Test
    @DisplayName("설정값·기준일 조회 : 성공 - 반영 이력이 없으면 기준일 null")
    void getMeta_success_noData() {
        // when
        MetaResponseDto meta = metaService.getMeta();

        // then
        assertThat(meta.getDataDate()).isNull();
        assertThat(meta.getPeriodEndYm()).isNotNull();
    }
}
