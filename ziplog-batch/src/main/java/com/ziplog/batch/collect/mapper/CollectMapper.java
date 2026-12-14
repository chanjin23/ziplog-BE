package com.ziplog.batch.collect.mapper;

import com.ziplog.batch.collect.client.MolitApiType;
import com.ziplog.batch.collect.dto.CollectAvgPages;
import com.ziplog.batch.collect.dto.CollectJobStatusCount;
import com.ziplog.batch.collect.dto.CollectRequest;
import com.ziplog.batch.collect.dto.CollectUnit;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 수집 요청·수집 job·raw 적재 (MyBatis, SQL 은 resources/mapper/collect/CollectMapper.xml). 트랜잭션 경계는 서비스가 정한다
 */
@Mapper
public interface CollectMapper {

    List<String> findEnabledSggCds();

    List<String> findAllSggCds();

    /**
     * 등록 직렬화: 트랜잭션이 끝날 때까지 advisory lock 을 잡는다
     */
    void lockRequestRegister();

    long countOverlappedRequests(@Param("types") List<MolitApiType> types
                               , @Param("sggCds") List<String> sggCds
                               , @Param("from") YearMonth from
                               , @Param("to") YearMonth to);

    long insertRequest(@Param("source") String source
                     , @Param("types") List<MolitApiType> types
                     , @Param("sggCds") List<String> sggCds
                     , @Param("from") YearMonth from
                     , @Param("to") YearMonth to
                     , @Param("reason") String reason
                     , @Param("unitCount") int unitCount);

    Optional<CollectRequest> findRequest(@Param("requestId") long requestId);

    /**
     * 폴링: 가장 오래된 PENDING 1건을 RUNNING 으로 바꾸고 id 를 돌려준다
     */
    Optional<Long> claimNextRequest();

    int updateRequestExecution(@Param("requestId") long requestId
                             , @Param("jobExecutionId") long jobExecutionId);

    int finishRequest(@Param("requestId") long requestId
                    , @Param("status") String status
                    , @Param("errorMessage") String errorMessage);

    List<CollectJobStatusCount> countJobsByStatus(@Param("requestId") long requestId);

    List<CollectAvgPages> findAvgPagesByType();

    long insertJob(@Param("unit") CollectUnit unit
                 , @Param("requestId") long requestId
                 , @Param("jobExecutionId") Long jobExecutionId);

    int finishJob(@Param("collectJobId") long collectJobId
                , @Param("status") String status
                , @Param("totalCount") Integer totalCount
                , @Param("pageCount") int pageCount
                , @Param("loadedCount") int loadedCount
                , @Param("resultCode") String resultCode
                , @Param("resultMsg") String resultMsg
                , @Param("errorMessage") String errorMessage);

    /**
     * 한 페이지 raw 적재 (다중 VALUES 한 문장). rows 는 type.fields 순서의 값 목록, item_no = startItemNo + 행 순번(0부터).
     * rows 가 비어 있으면 호출하지 않는다
     */
    int insertRawItems(@Param("type") MolitApiType type
                     , @Param("collectJobId") long collectJobId
                     , @Param("startItemNo") int startItemNo
                     , @Param("rows") List<List<String>> rows);

    int failRunningJobs(@Param("errorMessage") String errorMessage);

    int failRunningRequests(@Param("errorMessage") String errorMessage);
}
