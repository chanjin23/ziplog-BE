package com.ziplog.batch.collect.client;

import java.util.List;
import java.util.Map;
import lombok.Getter;

/**
 * 수집 API 6종 (SDD-002 §2.1, SDD-003 §6.1). 코드는 raw.collect_job.api_type 과 같다.
 * fields 는 응답 item 의 필드 목록이며, raw 컬럼명은 {@link #toColumn(String)} 으로 정한다
 */
@Getter
public enum MolitApiType {

    APT_TRADE("/RTMSDataSvcAptTrade/getRTMSDataSvcAptTrade", "DATA_GO_KR_APT_BRG_SERVICE_KEY",
            "raw.molit_apt_trade_raw", "200601",
            List.of("sggCd", "umdNm", "aptNm", "jibun", "aptDong", "buildYear", "dealYear", "dealMonth", "dealDay",
                    "dealAmount", "excluUseAr", "floor", "dealingGbn", "estateAgentSggNm", "rgstDate", "cdealType",
                    "cdealDay", "slerGbn", "buyerGbn", "landLeaseholdGbn")),
    APT_RENT("/RTMSDataSvcAptRent/getRTMSDataSvcAptRent", "DATA_GO_KR_APT_RENT_SERVICE_KEY",
            "raw.molit_apt_rent_raw", "201101",
            List.of("sggCd", "umdNm", "aptNm", "jibun", "aptSeq", "buildYear", "dealYear", "dealMonth", "dealDay",
                    "deposit", "monthlyRent", "excluUseAr", "floor", "contractTerm", "contractType", "useRRRight",
                    "preDeposit", "preMonthlyRent", "roadnm", "roadnmsggcd", "roadnmcd", "roadnmseq", "roadnmbcd",
                    "roadnmbonbun", "roadnmbubun")),
    // 연립다세대 매매는 경로 끝에 2 가 붙는다 (없으면 403)
    RH_TRADE("/RTMSDataSvcRHTrade2/getRTMSDataSvcRHTrade2", "DATA_GO_KR_RH_TRADE_SERVICE_KEY",
            "raw.molit_rh_trade_raw", "200601",
            List.of("sggCd", "umdNm", "mhouseNm", "jibun", "houseType", "buildYear", "dealYear", "dealMonth",
                    "dealDay", "dealAmount", "excluUseAr", "landAr", "floor", "dealingGbn", "estateAgentSggNm",
                    "rgstDate", "cdealType", "cdealDay", "slerGbn", "buyerGbn")),
    RH_RENT("/RTMSDataSvcRHRent/getRTMSDataSvcRHRent", "DATA_GO_KR_RH_RENT_SERVICE_KEY",
            "raw.molit_rh_rent_raw", "201101",
            List.of("sggCd", "umdNm", "mhouseNm", "jibun", "houseType", "buildYear", "dealYear", "dealMonth",
                    "dealDay", "deposit", "monthlyRent", "excluUseAr", "floor", "contractTerm", "contractType",
                    "useRRRight", "preDeposit", "preMonthlyRent")),
    OFFI_TRADE("/RTMSDataSvcOffiTrade/getRTMSDataSvcOffiTrade", "DATA_GO_KR_OFFI_TRADE_SERVICE_KEY",
            "raw.molit_offi_trade_raw", "200601",
            List.of("sggCd", "sggNm", "umdNm", "offiNm", "jibun", "buildYear", "dealYear", "dealMonth", "dealDay",
                    "dealAmount", "excluUseAr", "floor", "dealingGbn", "estateAgentSggNm", "cdealType", "cdealDay",
                    "slerGbn", "buyerGbn")),
    OFFI_RENT("/RTMSDataSvcOffiRent/getRTMSDataSvcOffiRent", "DATA_GO_KR_OFFI_RENT_SERVICE_KEY",
            "raw.molit_offi_rent_raw", "201101",
            List.of("sggCd", "sggNm", "umdNm", "offiNm", "jibun", "buildYear", "dealYear", "dealMonth", "dealDay",
                    "deposit", "monthlyRent", "excluUseAr", "floor", "contractTerm", "contractType", "useRRRight",
                    "preDeposit", "preMonthlyRent"));

    private final String path;                  // 호출 경로 (base-url 뒤)
    private final String serviceKeyProperty;    // .env 인증키 이름
    private final String rawTable;              // 적재 raw 테이블
    private final String startYm;               // 제공 시작월 YYYYMM (빌라·오피스텔은 미측정, SDD-003 O2)
    private final List<String> fields;          // 응답 item 필드
    private final List<String> columns;         // fields 와 같은 순서의 raw 컬럼

    MolitApiType(String path, String serviceKeyProperty, String rawTable, String startYm, List<String> fields) {
        this.path = path;
        this.serviceKeyProperty = serviceKeyProperty;
        this.rawTable = rawTable;
        this.startYm = startYm;
        this.fields = fields;
        this.columns = fields.stream().map(MolitApiType::toColumn).toList();
    }

    /**
     * core house_type (SDD-002 §6): APT_* → APT, RH_* → VILLA, OFFI_* → OFFICETEL
     */
    public String getHouseType() {
        return switch (this) {
            case APT_TRADE, APT_RENT -> "APT";
            case RH_TRADE, RH_RENT -> "VILLA";
            case OFFI_TRADE, OFFI_RENT -> "OFFICETEL";
        };
    }

    /**
     * raw 의 건물명 컬럼 (아파트 aptNm, 연립다세대 mhouseNm, 오피스텔 offiNm)
     */
    public String getBuildingNameColumn() {
        return switch (this) {
            case APT_TRADE, APT_RENT -> "apt_nm";
            case RH_TRADE, RH_RENT -> "mhouse_nm";
            case OFFI_TRADE, OFFI_RENT -> "offi_nm";
        };
    }

    public boolean isTrade() {
        return name().endsWith("_TRADE");
    }

    /**
     * core 반영 대상 테이블 (SDD-002 §6)
     */
    public String getCoreTable() {
        return isTrade() ? "core.trade" : "core.rent";
    }

    public static String toColumn(String field) {
        String override = ColumnOverrides.MAP.get(field);
        if (override != null) {
            return override;
        }
        return field.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase();
    }

    // 단순 camelCase → snake_case 로 안 되는 필드. enum 생성자에서 쓰므로 holder 클래스에 둔다 (초기화 순서)
    private static final class ColumnOverrides {
        private static final Map<String, String> MAP = Map.of(
                "useRRRight", "use_rr_right",
                "roadnm", "road_nm",
                "roadnmsggcd", "road_nm_sgg_cd",
                "roadnmcd", "road_nm_cd",
                "roadnmseq", "road_nm_seq",
                "roadnmbcd", "road_nm_bcd",
                "roadnmbonbun", "road_nm_bonbun",
                "roadnmbubun", "road_nm_bubun");
    }
}
