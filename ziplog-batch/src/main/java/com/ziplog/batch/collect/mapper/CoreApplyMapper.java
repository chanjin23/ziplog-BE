package com.ziplog.batch.collect.mapper;

import com.ziplog.batch.collect.dto.CollectUnit;
import com.ziplog.batch.collect.dto.CoreApplyTarget;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 2단계 정제 raw → core (SDD-003 §10). SQL 은 resources/mapper/collect/CoreApplyMapper.xml.
 * 단위 하나의 호출은 서비스가 트랜잭션 하나로 묶는다 (D19)
 */
@Mapper
public interface CoreApplyMapper {

    /**
     * 반영 대기 단위 중 after 다음 하나 (api_type → lawd_cd → deal_ymd 문자열 순). after 가 null 이면 처음부터
     */
    Optional<CollectUnit> findNextPendingUnit(@Param("after") CollectUnit after);

    /**
     * 단위의 최신 SUCCESS job (D18)
     */
    Optional<CoreApplyTarget> findLatestSuccessJob(@Param("unit") CollectUnit unit);

    int upsertBuildings(@Param("unit") CollectUnit unit
                      , @Param("collectJobId") long collectJobId);

    /**
     * APT_RENT 만: NULL 인 건물에 apt_seq·road_nm 을 채운다 (§10.3-3)
     */
    int fillAptSeqAndRoadNm(@Param("unit") CollectUnit unit
                          , @Param("collectJobId") long collectJobId);

    int deleteCore(@Param("unit") CollectUnit unit);

    int insertTrades(@Param("unit") CollectUnit unit
                   , @Param("collectJobId") long collectJobId);

    int insertRents(@Param("unit") CollectUnit unit
                  , @Param("collectJobId") long collectJobId);

    int markApplied(@Param("collectJobId") long collectJobId
                  , @Param("coreLoadedCount") int coreLoadedCount);

    /**
     * 같은 단위의 나머지 대기 job 은 반영 표시만 한다 (D18)
     */
    int markSuperseded(@Param("unit") CollectUnit unit);
}
