package com.example.fauna._common.filter;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static com.example.fauna._common.constant.CommonConstants.REQUEST_ID_HEADER;
import static com.example.fauna._common.constant.CommonConstants.REQUEST_ID_MDC_KEY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @BeforeEach
    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void generatesRequestIdWhenHeaderMissing() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] mdcDuringChain = {null};

        FilterChain chain = (req, res) -> mdcDuringChain[0] = MDC.get(REQUEST_ID_MDC_KEY);

        filter.doFilterInternal(request, response, chain);

        String responseId = response.getHeader(REQUEST_ID_HEADER);
        assertNotNull(responseId);
        assertFalse(responseId.isBlank());
        assertEquals(responseId, mdcDuringChain[0]);
        assertNull(MDC.get(REQUEST_ID_MDC_KEY));
    }

    @Test
    void reusesClientProvidedRequestId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(REQUEST_ID_HEADER, "client-req-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] mdcDuringChain = {null};

        FilterChain chain = (req, res) -> mdcDuringChain[0] = MDC.get(REQUEST_ID_MDC_KEY);

        filter.doFilterInternal(request, response, chain);

        assertEquals("client-req-123", response.getHeader(REQUEST_ID_HEADER));
        assertEquals("client-req-123", mdcDuringChain[0]);
        assertNull(MDC.get(REQUEST_ID_MDC_KEY));
    }

    @Test
    void generatesRequestIdWhenHeaderBlank() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(REQUEST_ID_HEADER, "   ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, (req, res) -> {});

        String responseId = response.getHeader(REQUEST_ID_HEADER);
        assertNotNull(responseId);
        assertFalse(responseId.isBlank());
        assertNull(MDC.get(REQUEST_ID_MDC_KEY));
    }

    @Test
    void clearsMdcWhenChainThrows() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(REQUEST_ID_HEADER, "failing-req");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThrows(RuntimeException.class, () ->
                filter.doFilterInternal(request, response, (req, res) -> {
                    throw new RuntimeException("boom");
                }));

        assertEquals("failing-req", response.getHeader(REQUEST_ID_HEADER));
        assertNull(MDC.get(REQUEST_ID_MDC_KEY));
    }
}
