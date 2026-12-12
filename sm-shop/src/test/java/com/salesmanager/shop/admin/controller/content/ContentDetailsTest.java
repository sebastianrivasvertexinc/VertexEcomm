package com.salesmanager.shop.admin.controller.content;

import com.salesmanager.core.business.services.catalog.product.relationship.ProductRelationshipService;
import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.content.ContentService;
import com.salesmanager.core.business.services.reference.language.LanguageService;
import com.salesmanager.core.model.content.Content;
import com.salesmanager.core.model.content.ContentDescription;
import com.salesmanager.core.model.content.ContentPosition;
import com.salesmanager.core.model.content.ContentType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.shop.admin.controller.ControllerConstants;
import com.salesmanager.shop.admin.model.web.Menu;
import com.salesmanager.shop.constants.Constants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockPageContext;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.tags.form.OptionsTag;
import org.springframework.web.servlet.tags.form.SelectTag;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

class ContentDetailsTest {
    private final ContentService contentService = mock(ContentService.class);
    private final MerchantStore store = new MerchantStore();
    private final Language english = new Language("en");
    private final Map<String, Menu> menus = Map.of("content", new Menu());
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws ServiceException {
        store.setId(1);
        store.setLanguages(List.of(english));
        ContentPagesController pages = new ContentPagesController();
        ContentBoxesController boxes = new ContentBoxesController();
        ReflectionTestUtils.setField(pages, "contentService", contentService);
        ReflectionTestUtils.setField(pages, "productRelationshipService", mock(ProductRelationshipService.class));
        ReflectionTestUtils.setField(boxes, "contentService", contentService);
        LanguageService languageService = mock(LanguageService.class);
        when(languageService.getLanguagesMap()).thenReturn(Map.of("en", english));
        ReflectionTestUtils.setField(pages, "languageService", languageService);
        ReflectionTestUtils.setField(boxes, "languageService", languageService);
        mvc = MockMvcBuilders.standaloneSetup(pages, boxes).build();
    }

    @ParameterizedTest
    @CsvSource({
            "pages,PAGE,application/x-www-form-urlencoded",
            "boxes,BOX,application/x-www-form-urlencoded",
            "pages,PAGE,multipart/form-data;boundary=banner-form",
            "boxes,BOX,multipart/form-data;boundary=banner-form"
    })
    void savesBannerWithTheContentTypeOfItsEditor(String route, ContentType type, String requestContentType)
            throws Exception {
        String html = "<p>Updated storefront banner</p>";
        mvc.perform(post("/admin/content/" + route + "/save.html").contentType(requestContentType)
                        .param("id", "7").param("code", "bannerImage")
                        .param("descriptions[0].language.code", "en")
                        .param("descriptions[0].name", "Banner")
                        .param("descriptions[0].description", html)
                        .requestAttr("MENUMAP", menus).requestAttr(Constants.ADMIN_STORE, store))
                .andExpect(status().isOk())
                .andExpect(view().name(ControllerConstants.Tiles.Content.contentPagesDetails))
                .andExpect(model().attributeHasNoErrors("content"))
                .andExpect(model().attribute("success", "success"));

        verify(contentService).saveOrUpdate(argThat(content -> content.getId().equals(7L)
                && content.getContentType() == type && content.getMerchantStore() == store
                && html.equals(content.getDescriptions().getFirst().getDescription())));
    }

    @ParameterizedTest
    @CsvSource({"pages,PAGE", "boxes,BOX"})
    void opensBannerDetailsWithItsSavedHtml(String route, ContentType type) throws Exception {
        Content banner = banner(type);
        when(contentService.getById(banner.getId())).thenReturn(banner);

        mvc.perform(get("/admin/content/" + route + "/details.html").param("id", "7")
                        .requestAttr("MENUMAP", menus).requestAttr(Constants.ADMIN_STORE, store))
                .andExpect(status().isOk())
                .andExpect(view().name(ControllerConstants.Tiles.Content.contentPagesDetails))
                .andExpect(model().attribute("content", banner))
                .andExpect(result -> {
                    Content content = (Content) result.getModelAndView().getModel().get("content");
                    assertEquals("<p>Store banner</p>", content.getDescriptions().get(0).getDescription());
                });
    }

    @Test
    void listsPagesThatAreMissingTheAdminLanguage() throws Exception {
        Content page = banner(ContentType.PAGE);
        page.getDescriptions().getFirst().setLanguage(new Language("fr"));
        page.getDescriptions().getFirst().setName("Bannière");
        when(contentService.listByType(List.of(ContentType.PAGE), store)).thenReturn(List.of(page));

        mvc.perform(post("/admin/content/page.html").param("contentType", "PAGE")
                        .requestAttr("LANGUAGE", english).requestAttr(Constants.ADMIN_STORE, store))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.data[0].name").value("Bannière"));
    }

    @Test
    void rendersBothBoxPositionsWithTheSavedPositionSelected() throws Exception {
        Content box = banner(ContentType.BOX);
        box.setId(2L);
        box.setContentPosition(ContentPosition.RIGHT);
        when(contentService.getById(2L)).thenReturn(box);
        Map<String, Object> model = mvc.perform(get("/admin/content/boxes/details.html").param("id", "2")
                        .requestAttr("MENUMAP", menus).requestAttr(Constants.ADMIN_STORE, store))
                .andExpect(status().isOk())
                .andReturn().getModelAndView().getModel();

        MockServletContext servletContext = new MockServletContext();
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
        MockHttpServletResponse response = new MockHttpServletResponse();
        try (StaticWebApplicationContext context = new StaticWebApplicationContext()) {
            context.setServletContext(servletContext);
            context.refresh();
            request.setAttribute(DispatcherServlet.WEB_APPLICATION_CONTEXT_ATTRIBUTE, context);
            request.setAttribute("content", model.get("content"));
            MockPageContext pageContext = new MockPageContext(servletContext, request, response);

            SelectTag select = new SelectTag();
            select.setPageContext(pageContext);
            select.setPath("content.contentPosition");
            OptionsTag options = new OptionsTag();
            options.setPageContext(pageContext);
            options.setParent(select);
            options.setItems(model.get("boxPositions"));

            select.doStartTag();
            options.doStartTag();
            options.doEndTag();
            select.doEndTag();
            select.doFinally();
        }

        String html = response.getContentAsString();
        assertTrue(html.contains("<option value=\"LEFT\">LEFT</option>"), html);
        assertTrue(html.contains("<option value=\"RIGHT\" selected=\"selected\">RIGHT</option>"), html);
    }

    @ParameterizedTest
    @CsvSource({"pages,BOX", "boxes,PAGE"})
    void redirectsMissingAndWrongTypeContentToTheExistingList(String route, ContentType wrongType) throws Exception {
        when(contentService.getById(7L)).thenReturn(banner(wrongType));
        for (String id : List.of("7", "8")) {
            mvc.perform(get("/admin/content/" + route + "/details.html").param("id", id)
                            .requestAttr("MENUMAP", menus).requestAttr(Constants.ADMIN_STORE, store))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/admin/content/" + route + "/list.html"));
        }
    }

    @ParameterizedTest
    @CsvSource({"7,0", "8,9998"})
    void checksWhetherAnExistingBannerCodeBelongsToTheRecordBeingEdited(String id, int expectedStatus)
            throws Exception {
        when(contentService.getByCode("bannerImage", store)).thenReturn(banner(ContentType.PAGE));

        mvc.perform(post("/admin/content/checkContentCode.html").param("id", id).param("code", "bannerImage")
                        .requestAttr(Constants.ADMIN_STORE, store))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.status").value(expectedStatus));
    }

    private Content banner(ContentType type) {
        Content content = new Content();
        content.setId(7L);
        content.setCode("bannerImage");
        content.setContentType(type);
        content.setMerchantStore(store);
        ContentDescription description = new ContentDescription();
        description.setLanguage(english);
        description.setDescription("<p>Store banner</p>");
        content.setDescriptions(List.of(description));
        return content;
    }
}
