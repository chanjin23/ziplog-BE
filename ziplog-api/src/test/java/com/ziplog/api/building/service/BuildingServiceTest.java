package com.ziplog.api.building.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

import com.ziplog.api.building.dto.BuildingDetailResponseDto;
import com.ziplog.api.building.dto.BuildingListResponseDto;
import com.ziplog.api.building.dto.BuildingTradeResponseDto;
import com.ziplog.api.common.code.ContractType;
import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.code.JeonseRatioLevel;
import com.ziplog.api.common.code.RatioBasis;
import com.ziplog.api.common.code.SizeBand;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.dto.PageRequestDto;
import com.ziplog.api.common.dto.PageResponse;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.region.dto.DongDetailResponseDto;
import com.ziplog.api.region.service.RegionService;
import com.ziplog.api.stat.dto.JeonseRatio;
import com.ziplog.api.stat.dto.Stat;
import com.ziplog.api.stat.dto.TrendPoint;
import com.ziplog.api.stat.dto.WolseBandStat;
import com.ziplog.api.support.IntegrationTestSupport;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

/**
 * 4.6 전세가율·4.8·4.9·4.11 을 sql/building-stat.sql 픽스처로 검증한다. 기대값은 픽스처에서 손으로 계산했다.
 * 12개월 = 2025-12 ~ 2026-11, 24개월 = 2024-12 ~ 2026-11. 기본 필터는 갱신 제외(계약구분 NULL 은 신규), 해제 거래 제외
 * <pre>
 * 서울 월세 구간 건수 d1 1 · d2 1 · d3 2 → 기본 dep = d3
 * 역삼래미안(9301, 아파트 r3 84㎡ + r15 33㎡)
 *   매매 [100000, 110000, 120000] → 110000 (해제 999999·기간 밖 90000 제외)
 *   전세 카드 [30000, 60000, 66000, 70000, 72000] → 66000 / 전세가율용 r3 [60000, 66000, 70000, 72000] → 68000
 *   전세가율 68000 / 110000 = 0.618 → 0.62 normal, 매매 3·전세 4 ≥ 3 → building
 *   갱신 포함이면 r3 전세 + 50000 → 66000 → 0.60
 * 빌라 동 r2: 매매 [40000(가), 42000, 50000(나)] → 42000, 전세 [30000, 32000(가), 34000, 36000(나)] → 33000 → 0.785 → 0.79 caution
 *   가빌라 r2 매매 1·전세 2, 나빌라 r2 매매 2·전세 2 → 둘 다 동 대체
 * 다아파트(9304) 월세 d3 [100, 120] 만 → 건물 매매·전세 없음 → 동 아파트 전세 최다 r3 → 0.62 dong
 * 미매칭오피스텔(9305, bjd_cd NULL) r1 매매 20000 ×3, 전세 17000 ×3 → 0.85 high, building (대체할 동 없음)
 * </pre>
 */
@Sql(scripts = {"/sql/cleanup.sql", "/sql/building-stat.sql"})
@Sql(scripts = "/sql/cleanup.sql", executionPhase = AFTER_TEST_METHOD)
class BuildingServiceTest extends IntegrationTestSupport {

    private static final String YEOKSAM = "1168010100";
    private static final long RAEMIAN = 9301L;
    private static final long GA_VILLA = 9302L;
    private static final long NA_VILLA = 9303L;
    private static final long DA_APT = 9304L;
    private static final long OFFICETEL = 9305L;

    @Autowired
    private BuildingService buildingService;

    @Autowired
    private RegionService regionService;

    @Test
    @DisplayName("동 상세 전세가율 : 성공 - 유형마다 전세 최다 크기 구간, 거래 없는 유형은 null")
    void getDong_jeonseRatios_success() {
        // when
        DongDetailResponseDto result = regionService.getDong(YEOKSAM, filter(null, null, null, null));

        // then
        assertThat(result.getJeonseRatios())
                .extracting(JeonseRatio::getHouseType, JeonseRatio::getSize, JeonseRatio::getRatio, JeonseRatio::getLevel,
                        JeonseRatio::getBasis, JeonseRatio::getSaleCount, JeonseRatio::getJeonseCount,
                        JeonseRatio::isSampleShortage)
                .containsExactly(
                        tuple(HouseType.APT, SizeBand.R3, new BigDecimal("0.62"), JeonseRatioLevel.NORMAL, RatioBasis.DONG,
                                3L, 4L, true),
                        tuple(HouseType.VILLA, SizeBand.R2, new BigDecimal("0.79"), JeonseRatioLevel.CAUTION, RatioBasis.DONG,
                                3L, 4L, true),
                        tuple(HouseType.OFFICETEL, SizeBand.R1, null, null, RatioBasis.DONG, 0L, 0L, true));
    }

    @Test
    @DisplayName("동 상세 전세가율 : 성공 - renew=1 이면 갱신 전세 포함, size 를 고르면 그 구간")
    void getDong_jeonseRatios_success_renewAndSize() {
        // when
        DongDetailResponseDto renew = regionService.getDong(YEOKSAM, filter("apt", null, "1", null));
        DongDetailResponseDto r1 = regionService.getDong(YEOKSAM, filter("villa", "r1", null, null));

        // then
        assertThat(renew.getJeonseRatios()).singleElement()
                .satisfies(ratio -> {
                    assertThat(ratio.getRatio()).isEqualByComparingTo("0.60");
                    assertThat(ratio.getJeonseCount()).isEqualTo(5);
                });
        assertThat(r1.getJeonseRatios()).singleElement()
                .satisfies(ratio -> {
                    assertThat(ratio.getSize()).isEqualTo(SizeBand.R1);
                    assertThat(ratio.getRatio()).isNull();
                    assertThat(ratio.getSaleCount()).isZero();
                    assertThat(ratio.getJeonseCount()).isEqualTo(1);
                });
    }

    @Test
    @DisplayName("건물 목록 조회 : 성공 - 거래 수 합계순, 서울 최다 구간 d3, 건물 우선·동 대체 전세가율")
    void getBuildings_success() {
        // when
        PageResponse<BuildingListResponseDto> result = buildingService.getBuildings(YEOKSAM, null,
                filter(null, null, null, null), page(null, null));

        // then
        assertThat(result.getTotalElements()).isEqualTo(4);
        assertThat(result.isHasNext()).isFalse();
        assertThat(result.getContent())
                .extracting(BuildingListResponseDto::getBuildingId, item -> item.getWolse().getDep(),
                        item -> item.getJeonseRatio().getBasis(), item -> item.getJeonseRatio().getRatio())
                .containsExactly(
                        tuple(RAEMIAN, DepositBand.D3, RatioBasis.BUILDING, new BigDecimal("0.62")),
                        tuple(NA_VILLA, DepositBand.D3, RatioBasis.DONG, new BigDecimal("0.79")),
                        tuple(GA_VILLA, DepositBand.D3, RatioBasis.DONG, new BigDecimal("0.79")),
                        tuple(DA_APT, DepositBand.D3, RatioBasis.DONG, new BigDecimal("0.62")));

        BuildingListResponseDto raemian = result.getContent().get(0);
        assertThat(raemian.getName()).isEqualTo("역삼래미안");
        assertThat(raemian.getHouseType()).isEqualTo(HouseType.APT);
        assertThat(raemian.getJibun()).isEqualTo("10");
        assertStat(raemian.getSale(), 110000L, 3, true);
        assertStat(raemian.getJeonse(), 66000L, 5, false);
        assertStat(raemian.getWolse().getStat(), null, 0, true);
        assertStat(result.getContent().get(3).getWolse().getStat(), 110L, 2, true);
    }

    @Test
    @DisplayName("건물 목록 조회 : 성공 - dep=d1 이면 그 구간 월세만 세어 거래 0건 건물은 빠진다")
    void getBuildings_success_depExcludesEmpty() {
        // when
        PageResponse<BuildingListResponseDto> result = buildingService.getBuildings(YEOKSAM, null,
                filter(null, null, null, "d1"), page(null, null));

        // then
        assertThat(result.getContent()).extracting(BuildingListResponseDto::getBuildingId)
                .containsExactly(RAEMIAN, NA_VILLA, GA_VILLA);
        assertStat(result.getContent().get(0).getWolse().getStat(), 200L, 1, true);
    }

    @Test
    @DisplayName("건물 목록 조회 : 성공 - 이름순, 유형 필터, 페이징")
    void getBuildings_success_sortFilterPaging() {
        // when
        PageResponse<BuildingListResponseDto> byName = buildingService.getBuildings(YEOKSAM, "name",
                filter(null, null, null, null), page(null, null));
        PageResponse<BuildingListResponseDto> villa = buildingService.getBuildings(YEOKSAM, null,
                filter("villa", null, null, null), page(null, null));
        PageResponse<BuildingListResponseDto> second = buildingService.getBuildings(YEOKSAM, null,
                filter(null, null, null, null), page(1, 2));

        // then
        assertThat(byName.getContent()).extracting(BuildingListResponseDto::getName)
                .containsExactly("가빌라", "나빌라", "다아파트", "역삼래미안");
        assertThat(villa.getContent()).extracting(BuildingListResponseDto::getBuildingId)
                .containsExactly(NA_VILLA, GA_VILLA);
        assertThat(second.getContent()).extracting(BuildingListResponseDto::getBuildingId)
                .containsExactly(GA_VILLA, DA_APT);
        assertThat(second.getPage()).isEqualTo(1);
        assertThat(second.getPageSize()).isEqualTo(2);
        assertThat(second.isHasNext()).isFalse();
    }

    @Test
    @DisplayName("건물 목록 조회 : 실패 - 없는 동, 잘못된 정렬·페이지 크기")
    void getBuildings_fail() {
        assertThatThrownBy(() -> buildingService.getBuildings("1168000000", null, filter(null, null, null, null),
                page(null, null)))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.DONG_NOT_FOUND_BY_BJD_CD);
        assertThatThrownBy(() -> buildingService.getBuildings(YEOKSAM, "price", filter(null, null, null, null),
                page(null, null)))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_PARAMETER);
        assertThatThrownBy(() -> buildingService.getBuildings(YEOKSAM, null, filter(null, null, null, null),
                page(0, 101)))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_PARAMETER);
    }

    @Test
    @DisplayName("건물 상세 조회 : 성공 - 머리글·면적·카드·건물 기준 전세가율")
    void getBuilding_success() {
        // when
        BuildingDetailResponseDto result = buildingService.getBuilding(RAEMIAN, filter(null, null, null, null));

        // then
        assertThat(result.getName()).isEqualTo("역삼래미안");
        assertThat(result.getHouseType()).isEqualTo(HouseType.APT);
        assertThat(result.getSggCd()).isEqualTo("11680");
        assertThat(result.getGuName()).isEqualTo("강남구");
        assertThat(result.getBjdCd()).isEqualTo(YEOKSAM);
        assertThat(result.getDongName()).isEqualTo("역삼동");
        assertThat(result.getTradeCount24m()).isEqualTo(12);
        assertThat(result.getAreas()).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("33"), new BigDecimal("84"));
        assertStat(result.getCards().getSale().getStat(), 110000L, 3, true);
        assertStat(result.getCards().getJeonse().getStat(), 66000L, 5, false);
        assertThat(result.getCards().getWolse().getBands())
                .extracting(WolseBandStat::getDep, band -> band.getStat().getMedian(), band -> band.getStat().getCount())
                .containsExactly(tuple(DepositBand.D1, 200L, 1L), tuple(DepositBand.D2, 150L, 1L),
                        tuple(DepositBand.D3, null, 0L));
        assertThat(result.getCards().getWolse().getTrendDep()).isEqualTo(DepositBand.D3);
        assertThat(result.getCards().getSale().getTrend())
                .filteredOn(point -> point.getCount() > 0)
                .extracting(TrendPoint::getYm, TrendPoint::getMedian, TrendPoint::isReporting)
                .containsExactly(tuple(YearMonth.of(2025, 6), 90000L, false), tuple(YearMonth.of(2026, 3), 110000L, false),
                        tuple(YearMonth.of(2026, 8), 120000L, false), tuple(YearMonth.of(2026, 11), 100000L, true));

        JeonseRatio ratio = result.getJeonseRatio();
        assertThat(ratio.getBasis()).isEqualTo(RatioBasis.BUILDING);
        assertThat(ratio.getSize()).isEqualTo(SizeBand.R3);
        assertThat(ratio.getRatio()).isEqualByComparingTo("0.62");
        assertThat(ratio.getLevel()).isEqualTo(JeonseRatioLevel.NORMAL);
        assertThat(ratio.getSaleCount()).isEqualTo(3);
        assertThat(ratio.getJeonseCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("건물 상세 조회 : 성공 - 법정동 매칭 실패 건물은 구 이름을 core.region 에서, 전세가율은 건물 기준 high")
    void getBuilding_success_unmatchedDong() {
        // when
        BuildingDetailResponseDto result = buildingService.getBuilding(OFFICETEL, filter(null, null, null, null));

        // then
        assertThat(result.getGuName()).isEqualTo("강남구");
        assertThat(result.getBjdCd()).isNull();
        assertThat(result.getDongName()).isNull();
        assertThat(result.getTradeCount24m()).isEqualTo(6);
        assertThat(result.getJeonseRatio())
                .extracting(JeonseRatio::getBasis, JeonseRatio::getSize, JeonseRatio::getRatio, JeonseRatio::getLevel)
                .containsExactly(RatioBasis.BUILDING, SizeBand.R1, new BigDecimal("0.85"), JeonseRatioLevel.HIGH);
    }

    @Test
    @DisplayName("건물 상세 조회 : 성공 - house 필터에 없는 유형이면 카드·전세가율 모두 거래 0건")
    void getBuilding_success_houseExcluded() {
        // when
        BuildingDetailResponseDto result = buildingService.getBuilding(GA_VILLA, filter("apt", null, null, null));

        // then
        assertThat(result.getHouseType()).isEqualTo(HouseType.VILLA);
        assertStat(result.getCards().getSale().getStat(), null, 0, true);
        assertStat(result.getCards().getJeonse().getStat(), null, 0, true);
        assertThat(result.getJeonseRatio())
                .extracting(JeonseRatio::getHouseType, JeonseRatio::getBasis, JeonseRatio::getRatio,
                        JeonseRatio::getSaleCount, JeonseRatio::getJeonseCount)
                .containsExactly(HouseType.VILLA, RatioBasis.BUILDING, null, 0L, 0L);
    }

    @Test
    @DisplayName("건물 상세 조회 : 성공 - size 를 고르면 그 구간으로, 건물·동 모두 매매가 없으면 ratio null")
    void getBuilding_success_sizeRequested() {
        // when
        BuildingDetailResponseDto result = buildingService.getBuilding(NA_VILLA, filter(null, "r1", null, null));

        // then
        assertThat(result.getJeonseRatio())
                .extracting(JeonseRatio::getSize, JeonseRatio::getBasis, JeonseRatio::getRatio,
                        JeonseRatio::getSaleCount, JeonseRatio::getJeonseCount)
                .containsExactly(SizeBand.R1, RatioBasis.DONG, null, 0L, 1L);
    }

    @Test
    @DisplayName("건물 상세 조회 : 실패 - 없는 건물")
    void getBuilding_fail_notFound() {
        assertThatThrownBy(() -> buildingService.getBuilding(1L, filter(null, null, null, null)))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.BUILDING_NOT_FOUND_BY_ID);
    }

    @Test
    @DisplayName("건물 거래 내역 조회 : 성공 - 24개월 최신순, 해제·갱신 제외, 매매·전월세 값 표현")
    void getTrades_success() {
        // when
        PageResponse<BuildingTradeResponseDto> result = buildingService.getTrades(RAEMIAN, null,
                filter(null, null, null, null), page(0, 3));

        // then
        assertThat(result.getTotalElements()).isEqualTo(11);
        assertThat(result.isHasNext()).isTrue();
        assertThat(result.getContent())
                .extracting(BuildingTradeResponseDto::getDealDate, BuildingTradeResponseDto::getDealType,
                        BuildingTradeResponseDto::getFloor, BuildingTradeResponseDto::getPrice,
                        BuildingTradeResponseDto::getDeposit, BuildingTradeResponseDto::getMonthlyRent,
                        BuildingTradeResponseDto::getContractType, BuildingTradeResponseDto::isReporting)
                .containsExactly(
                        tuple(LocalDate.of(2026, 11, 20), DealType.SALE, 5, 100000L, null, null, null, true),
                        tuple(LocalDate.of(2026, 11, 5), DealType.JEONSE, 6, null, 60000L, 0L, ContractType.NEW, true),
                        tuple(LocalDate.of(2026, 10, 1), DealType.WOLSE, 4, null, 1000L, 200L, ContractType.NEW, false));
        assertThat(result.getContent().get(0).getArea()).isEqualByComparingTo("84");
    }

    @Test
    @DisplayName("건물 거래 내역 조회 : 성공 - 탭·갱신·크기 필터, 계약구분 NULL 은 null 로")
    void getTrades_success_filters() {
        // when
        PageResponse<BuildingTradeResponseDto> sale = buildingService.getTrades(RAEMIAN, "sale",
                filter(null, null, null, null), page(null, null));
        PageResponse<BuildingTradeResponseDto> renew = buildingService.getTrades(RAEMIAN, "all",
                filter(null, null, "1", null), page(null, null));
        PageResponse<BuildingTradeResponseDto> r15 = buildingService.getTrades(RAEMIAN, "jeonse",
                filter(null, "r15", null, null), page(null, null));
        PageResponse<BuildingTradeResponseDto> all = buildingService.getTrades(RAEMIAN, null,
                filter(null, null, null, null), page(null, null));

        // then
        assertThat(sale.getContent()).extracting(BuildingTradeResponseDto::getDealDate)
                .containsExactly(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 8, 10), LocalDate.of(2026, 3, 10),
                        LocalDate.of(2025, 6, 15));
        assertThat(renew.getTotalElements()).isEqualTo(12);
        assertThat(r15.getContent()).extracting(BuildingTradeResponseDto::getDeposit).containsExactly(30000L);
        assertThat(all.getContent()).filteredOn(trade -> trade.getDealDate().equals(LocalDate.of(2026, 9, 5)))
                .singleElement()
                .satisfies(trade -> assertThat(trade.getContractType()).isNull());
    }

    @Test
    @DisplayName("건물 거래 내역 조회 : 실패 - 잘못된 탭, 없는 건물")
    void getTrades_fail() {
        assertThatThrownBy(() -> buildingService.getTrades(RAEMIAN, "rent", filter(null, null, null, null),
                page(null, null)))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_PARAMETER);
        assertThatThrownBy(() -> buildingService.getTrades(1L, null, filter(null, null, null, null), page(null, null)))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.BUILDING_NOT_FOUND_BY_ID);
    }

    private static FilterRequestDto filter(String house, String size, String renew, String dep) {
        return new FilterRequestDto(house, size, null, renew, null, dep);
    }

    private static PageRequestDto page(Integer page, Integer pageSize) {
        return new PageRequestDto(page, pageSize);
    }

    private static void assertStat(Stat stat, Long median, long count, boolean sampleShortage) {
        assertThat(stat.getMedian()).isEqualTo(median);
        assertThat(stat.getCount()).isEqualTo(count);
        assertThat(stat.isSampleShortage()).isEqualTo(sampleShortage);
    }
}
