package com.salesmanager.shop.store.api.v1.product;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.tags.Tags;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;

import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.shop.model.catalog.product.inventory.PersistableInventory;
import com.salesmanager.shop.model.catalog.product.inventory.ReadableInventory;
import com.salesmanager.shop.model.entity.ReadableEntityList;
import com.salesmanager.shop.store.controller.product.facade.ProductInventoryFacade;

import io.swagger.v3.oas.annotations.Parameter;

@Controller
@RequestMapping("/api/v1")

@Tags({
    @Tag(name = "Product inventory resource", description = "Manage inventory for a given product")
})
public class ProductInventoryApi {
  
  @Autowired
  private ProductInventoryFacade productInventoryFacade;
  
  private static final Logger LOGGER = LoggerFactory.getLogger(ProductInventoryApi.class);

  @ResponseStatus(HttpStatus.CREATED)
  @RequestMapping(
      value = {"/private/product/inventory"},
      method = RequestMethod.POST)
  @Parameters({
      @Parameter(name = "store", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "DEFAULT")),
      @Parameter(name = "lang", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "en"))
  })
  public @ResponseBody ReadableInventory create(
      @Valid @RequestBody PersistableInventory inventory,
            @Parameter(hidden = true) MerchantStore merchantStore,
            @Parameter(hidden = true) Language language) {
    return productInventoryFacade.add(inventory.getProductId(), inventory, merchantStore, language);
  }
  
  @ResponseStatus(HttpStatus.OK)
  @RequestMapping(
      value = {"/private/product/{productId}/inventory/{id}"},
      method = RequestMethod.PUT)
  @Parameters({
      @Parameter(name = "store", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "DEFAULT")),
      @Parameter(name = "lang", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "en"))
  })
  public void update(
      @PathVariable Long productId,
      @PathVariable Long id,
      @Valid @RequestBody PersistableInventory inventory,
            @Parameter(hidden = true) MerchantStore merchantStore,
            @Parameter(hidden = true) Language language,
      HttpServletRequest request,
      HttpServletResponse response) {
      inventory.setId(id);
      inventory.setProductId(productId);
      productInventoryFacade.update(productId, inventory, merchantStore, language);

  }
  
  @ResponseStatus(HttpStatus.OK)
  @RequestMapping(
      value = {"/private/product/inventory/{id}"},
      method = RequestMethod.DELETE)
  @Parameters({
      @Parameter(name = "store", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "DEFAULT")),
      @Parameter(name = "lang", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "en"))
  })
  public void delete(
            @PathVariable Long id,
            @Parameter(hidden = true) MerchantStore merchantStore,
            @Parameter(hidden = true) Language language,
      HttpServletRequest request,
      HttpServletResponse response) {

    productInventoryFacade.delete(id, merchantStore);


  }
  
  @ResponseStatus(HttpStatus.OK)
  @RequestMapping(
      value = {"/private/product/{id}/inventory"},
      method = RequestMethod.GET)
  @Parameters({
      @Parameter(name = "store", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "DEFAULT")),
      @Parameter(name = "lang", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "en"))
  })
  public @ResponseBody
  ReadableEntityList<ReadableInventory> get(
            @PathVariable Long id,
            @Parameter(hidden = true) MerchantStore merchantStore,
            @Parameter(hidden = true) Language language,
            @RequestParam(value = "child", required = false) String child,
            @RequestParam(value = "page", required = false, defaultValue="0") Integer page,
            @RequestParam(value = "count", required = false, defaultValue="10") Integer count) {
    
    
      return productInventoryFacade.getInventory(id, merchantStore, child, language, page, count);

  }
  
  @ResponseStatus(HttpStatus.OK)
  @RequestMapping(
      value = {"/private/product/{id}/inventory/{inventoryId}"},
      method = RequestMethod.GET)
  @Parameters({
      @Parameter(name = "store", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "DEFAULT")),
      @Parameter(name = "lang", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "en"))
  })
  public @ResponseBody ReadableInventory get(
            @PathVariable Long id,
            @PathVariable Long inventoryId,
            @Parameter(hidden = true) MerchantStore merchantStore,
            @Parameter(hidden = true) Language language,
      HttpServletRequest request,
      HttpServletResponse response) {
    
    
      return productInventoryFacade.get(id, inventoryId, merchantStore, language);

  }
  
  @ResponseStatus(HttpStatus.OK)
  @RequestMapping(
      value = {"/private/product/{id}/inventory/store/{code}"},
      method = RequestMethod.GET)
  @Parameters({
      @Parameter(name = "store", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "DEFAULT")),
      @Parameter(name = "lang", in = ParameterIn.QUERY, schema = @Schema(type = "string", defaultValue = "en"))
  })
  public @ResponseBody ReadableInventory get(
            @PathVariable Long id,
            @PathVariable String code,
            @Parameter(hidden = true) MerchantStore merchantStore,
            @Parameter(hidden = true) Language language,
      HttpServletRequest request,
      HttpServletResponse response) {
    
    
      return productInventoryFacade.get(id, code, language);

  }


}
