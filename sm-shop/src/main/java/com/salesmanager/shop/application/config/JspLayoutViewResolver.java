package com.salesmanager.shop.application.config;

import java.io.IOException;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.view.InternalResourceViewResolver;
import org.springframework.web.servlet.view.JstlView;

/**
 * Resolves the existing controller view names to JSP layouts and their page fragments.
 */
final class JspLayoutViewResolver extends InternalResourceViewResolver {

  private static final Pattern THEME_NAME = Pattern.compile("[a-zA-Z0-9_-]+");
  private static final String STOREFRONT_TEMPLATES = "/pages/shop/templates/";
  private static final String THEME_PLACEHOLDER = "{theme}";

  private final Properties pagePaths;

  JspLayoutViewResolver() throws IOException {
    pagePaths = PropertiesLoaderUtils.loadProperties(new ClassPathResource("jsp-views.properties"));
    setOrder(0);
  }

  @Override
  protected View loadView(String viewName, Locale locale) throws Exception {
    String adminPage = pagePaths.getProperty("admin." + viewName);
    if (adminPage != null) {
      String layout = "admin-content-filebrowser".equals(viewName) ? "noSkinLayout" : "layout";
      return layoutView(viewName, "/layout/admin/" + layout + ".jsp", adminPage, false);
    }

    int separator = viewName.lastIndexOf('.');
    if (separator < 0) {
      return null;
    }

    String pageName = viewName.substring(0, separator);
    String page = pagePaths.getProperty("shop." + viewName);
    if (page == null) {
      page = pagePaths.getProperty("shop." + pageName + ".*");
    }
    String theme = viewName.substring(separator + 1);
    if (page == null || !THEME_NAME.matcher(theme).matches()) {
      return null;
    }

    String layout = STOREFRONT_TEMPLATES + theme + "/catalogLayout.jsp";
    if (getServletContext().getResource(layout) == null) {
      return null;
    }

    String body = page.replace(THEME_PLACEHOLDER, theme);
    // Some themes omit optional pages such as the manufacturer listing.
    if (getServletContext().getResource(body) == null) {
      body = "";
    }
    return layoutView(viewName, layout, body, "accessDenied".equals(pageName));
  }

  private View layoutView(String viewName, String layout, String body, boolean hideStorefrontSections) {
    JstlView view = new JstlView(layout);
    view.setPreventDispatchLoop(true);
    view.addStaticAttribute("jspLayoutBody", body);
    view.addStaticAttribute("jspLayoutHideStorefrontSections", hideStorefrontSections);
    return applyLifecycleMethods(viewName, view);
  }
}
