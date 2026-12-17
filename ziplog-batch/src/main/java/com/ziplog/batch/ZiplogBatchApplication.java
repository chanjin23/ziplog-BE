package com.ziplog.batch;

import com.ziplog.batch.collect.command.CollectRequestCommand;
import java.util.Arrays;
import java.util.stream.Stream;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootApplication
public class ZiplogBatchApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(ZiplogBatchApplication.class);
		if (!CollectRequestCommand.isCommandMode(args)) {
			// 상주 모드: Flyway migrate → 기동 정리 → 폴링·정기 수집, actuator(health)
			application.run(args);
			return;
		}
		// 수동 등록 모드 (SDD-003 D7): 웹·스케줄러·기동 정리 없이 요청만 등록하고 종료
		application.setWebApplicationType(WebApplicationType.NONE);
		// 파일 로그도 끈다: 상주 batch 와 같은 파일을 쓰면 날짜가 바뀔 때 깨진다 (SDD-005 D15). 콘솔에는 그대로 나온다
		String[] commandArgs = Stream.concat(Arrays.stream(args),
						Stream.of("--ziplog.collect.worker-enabled=false", "--logging.file.name="))
				.toArray(String[]::new);
		ConfigurableApplicationContext context = application.run(commandArgs);
		System.exit(SpringApplication.exit(context));
	}

}
