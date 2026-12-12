package com.salesmanager.shop.store.api.v1.content;

import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.shop.store.api.exception.RestErrorHandler;
import com.salesmanager.shop.store.controller.content.facade.ContentFacade;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ContentFileDeleteBindingTest {

    private static final String PATH = "/api/v1/private/content/";
    private final ContentFacade facade = mock(ContentFacade.class);
    private final MockMvc mvc;

    ContentFileDeleteBindingTest() {
        ContentApi controller = new ContentApi();
        ReflectionTestUtils.setField(controller, "contentFacade", facade);
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new RestErrorHandler()).build();
    }

    @Test
    void takesTheFileTypeFromTheRequestParameter() throws Exception {
        mvc.perform(delete(PATH).contentType(MediaType.APPLICATION_JSON)
                        .queryParam("name", "banner.png").queryParam("contentType", "IMAGE"))
                .andExpect(status().isOk());

        verify(facade).delete(any(MerchantStore.class), eq("banner.png"), eq("IMAGE"));
    }

    @Test
    void rejectsAnHttpContentTypeWithoutAFileTypeParameter() throws Exception {
        mvc.perform(delete(PATH).contentType(MediaType.APPLICATION_JSON).queryParam("name", "banner.png"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Provide a valid contentType parameter."));

        verifyNoInteractions(facade);
    }
}
