package com.ziplog.batch.collect.command;

import com.ziplog.batch.collect.client.MolitApiType;
import com.ziplog.batch.collect.dto.CollectRequest;
import com.ziplog.batch.collect.dto.CollectRequestCreateRequestDto;
import com.ziplog.batch.collect.service.CollectRequestService;
import com.ziplog.batch.common.exception.ErrorCode;
import com.ziplog.batch.common.exception.GlobalException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 수동 요청 등록 모드 (D7): --collect.request={종류|ALL}:{법정동코드 5자리|ALL}:{yyyy-MM}:{yyyy-MM} [--collect.reason=…]
 * 검증 후 MANUAL 요청을 INSERT 하고 종료한다. 실행은 상주 batch 의 폴링이 한다
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(CollectRequestCommand.REQUEST_ARG)
public class CollectRequestCommand implements ApplicationRunner, ExitCodeGenerator {

    public static final String REQUEST_ARG = "collect.request";
    public static final String REASON_ARG = "collect.reason";
    private static final String ALL = "ALL";

    private final CollectRequestService collectRequestService;
    private int exitCode;

    public static boolean isCommandMode(String[] args) {
        return Arrays.stream(args).anyMatch(arg -> arg.startsWith("--" + REQUEST_ARG + "="));
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            CollectRequestCreateRequestDto dto = parse(single(args, REQUEST_ARG), single(args, REASON_ARG));
            CollectRequest request = collectRequestService.register(dto).orElseThrow();
            log.info("수집 요청 등록 완료: requestId={}, unitCount={}, 예상 호출 수 약 {}회. 상주 batch 가 실행한다",
                    request.collectRequestId(), request.unitCount(), collectRequestService.estimateCalls(request));
        } catch (GlobalException e) {
            log.error("수집 요청 등록 실패: {}", e.getMessage());
            exitCode = 1;
        }
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }

    static CollectRequestCreateRequestDto parse(String value, String reason) {
        String[] parts = value == null ? new String[0] : value.split(":", -1);
        if (parts.length != 4) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER,
                    "형식: {종류|ALL}:{법정동코드 5자리|ALL}:{yyyy-MM}:{yyyy-MM}, 입력: " + value);
        }
        List<String> types = ALL.equalsIgnoreCase(parts[0])
                ? Arrays.stream(MolitApiType.values()).map(Enum::name).toList()
                : split(parts[0]);
        List<String> sggCds = ALL.equalsIgnoreCase(parts[1]) ? List.of() : split(parts[1]);
        try {
            return new CollectRequestCreateRequestDto(CollectRequestService.SOURCE_MANUAL, types, sggCds,
                    YearMonth.parse(parts[2].trim()), YearMonth.parse(parts[3].trim()), reason);
        } catch (DateTimeParseException e) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER, "기간은 yyyy-MM: " + value, e);
        }
    }

    private static List<String> split(String csv) {
        return Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .map(String::toUpperCase).toList();
    }

    private static String single(ApplicationArguments args, String name) {
        List<String> values = args.getOptionValues(name);
        return values == null || values.isEmpty() ? null : values.getFirst();
    }
}
