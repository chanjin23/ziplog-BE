package com.ziplog.batch.collect.client;

import com.ziplog.batch.common.exception.ErrorCode;
import com.ziplog.batch.common.exception.GlobalException;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.springframework.stereotype.Component;

/**
 * 6종 공통 StAX 파서 (SDD-003 D11). item 의 자식 요소를 이름 그대로 Map 에 담는다.
 * 정상 응답(response/header/resultCode)과 게이트웨이 오류 응답(OpenAPI_ServiceResponse/returnReasonCode)을 모두 읽는다
 */
@Component
public class MolitXmlParser {

    private final XMLInputFactory factory;

    public MolitXmlParser() {
        factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_COALESCING, true);
    }

    public MolitPage parse(byte[] body) {
        if (body == null || body.length == 0) {
            throw new GlobalException(ErrorCode.MOLIT_API_PARSE_FAILED, "빈 응답");
        }
        XMLStreamReader reader = null;
        try {
            reader = factory.createXMLStreamReader(new ByteArrayInputStream(body));
            String resultCode = null;
            String resultMsg = null;
            Integer totalCount = null;
            List<Map<String, String>> items = new ArrayList<>();

            // 문서를 위에서부터 한 번 훑으며 여는 태그만 본다. 필요한 태그만 골라 읽고 나머지는 건너뛴다
            while (reader.hasNext()) {
                if (reader.next() != XMLStreamConstants.START_ELEMENT) {
                    continue;
                }
                switch (reader.getLocalName()) {
                    case "item" -> items.add(readItem(reader));
                    // 오른쪽 이름은 인증키 오류 같은 게이트웨이 오류 응답(<OpenAPI_ServiceResponse>)의 태그
                    case "resultCode", "returnReasonCode" -> resultCode = reader.getElementText().trim();
                    case "resultMsg", "returnAuthMsg" -> resultMsg = reader.getElementText().trim();
                    case "totalCount" -> totalCount = parseCount(reader.getElementText());
                    default -> {
                    }
                }
            }
            if (resultCode == null) {
                throw new GlobalException(ErrorCode.MOLIT_API_PARSE_FAILED, "resultCode 없음");
            }
            return new MolitPage(resultCode, resultMsg, totalCount, items);
        } catch (XMLStreamException e) {
            throw new GlobalException(ErrorCode.MOLIT_API_PARSE_FAILED, e.getMessage(), e);
        } finally {
            close(reader);
        }
    }

    // <item> 안의 자식 요소를 </item> 까지 읽는다
    private Map<String, String> readItem(XMLStreamReader reader) throws XMLStreamException {
        Map<String, String> item = new LinkedHashMap<>();
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                item.put(reader.getLocalName(), reader.getElementText());
            } else if (event == XMLStreamConstants.END_ELEMENT && "item".equals(reader.getLocalName())) {
                break;
            }
        }
        return item;
    }

    private Integer parseCount(String text) {
        try {
            return Integer.valueOf(text.trim());
        } catch (NumberFormatException e) {
            throw new GlobalException(ErrorCode.MOLIT_API_PARSE_FAILED, "totalCount=" + text, e);
        }
    }

    private void close(XMLStreamReader reader) {
        if (reader == null) {
            return;
        }
        try {
            reader.close();
        } catch (XMLStreamException ignored) {
            // 닫기 실패는 결과에 영향이 없다
        }
    }
}
