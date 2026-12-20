package com.xiaomitool.v2.inet;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CustomHttpRequestTest {
    @Test
    public void requestTypeNamesDoNotRecurse() {
        assertEquals("GET", CustomHttpRequest.Type.GET.getType());
        assertEquals("POST", CustomHttpRequest.Type.POST.getType());
        assertEquals("HEAD", CustomHttpRequest.Type.HEAD.getType());
    }
}
