package com.salesmanager.shop.admin.controller.products;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.modules.cms.product.ProductFileManager;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.catalog.product.image.ProductImageService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.availability.ProductAvailability;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.catalog.product.file.ProductImageSize;
import com.salesmanager.core.model.catalog.product.image.ProductImage;
import com.salesmanager.core.model.catalog.product.price.ProductPrice;
import com.salesmanager.core.model.catalog.product.price.ProductPriceDescription;
import com.salesmanager.core.model.content.FileContentType;
import com.salesmanager.core.model.content.ImageContentFile;
import com.salesmanager.core.model.content.OutputContentFile;
import com.salesmanager.core.model.merchant.MerchantStore;

@Service
public class HeadquartersProductCopyService {

    private static final Logger LOGGER = LoggerFactory.getLogger(HeadquartersProductCopyService.class);
    private static final BigDecimal CENTIMETRES_PER_INCH = new BigDecimal("2.54");
    private static final BigDecimal KILOGRAMS_PER_POUND = new BigDecimal("0.45359237");

    private final EntityManager entities;
    private final ProductService products;
    private final ProductImageService images;
    private final ProductFileManager imageFiles;

    public HeadquartersProductCopyService(EntityManager entities, ProductService products,
            ProductImageService images, ProductFileManager imageFiles) {
        this.entities = entities;
        this.products = products;
        this.images = images;
        this.imageFiles = imageFiles;
    }

    @Transactional(rollbackFor = Exception.class)
    public CopyResult copy(MerchantStore headquarters, int destinationId, Set<Long> selectedIds) throws ServiceException {
        MerchantStore destination = entities.find(MerchantStore.class, destinationId, LockModeType.PESSIMISTIC_WRITE);
        if (destination == null || destination.getId().equals(headquarters.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a local store to copy products to.");
        }

        List<Product> selected = entities.createQuery("""
                select p from Product p
                where p.merchantStore.id = :hq and p.id in :ids
                order by p.id
                """, Product.class).setParameter("hq", headquarters.getId()).setParameter("ids", selectedIds).getResultList();
        if (selected.size() != selectedIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select products from the HQ catalogue.");
        }
        List<String> selectedSkus = selected.stream().map(product -> product.getSku().toLowerCase(Locale.ROOT)).toList();
        Set<String> existingSkus = new HashSet<>(entities.createQuery("""
                select lower(p.sku) from Product p
                where p.merchantStore.id = :store and lower(p.sku) in :skus
                """, String.class).setParameter("store", destinationId).setParameter("skus", selectedSkus).getResultList());

        int copied = 0;
        int unavailableImages = 0;
        for (Product source : selected) {
            if (!existingSkus.add(source.getSku().toLowerCase(Locale.ROOT))) {
                continue;
            }
            Product draft = draft(source, headquarters, destination);
            products.save(draft);
            unavailableImages += copyImages(source, draft, headquarters);
            copied++;
        }
        return new CopyResult(copied, selected.size() - copied, unavailableImages);
    }

    private Product draft(Product source, MerchantStore headquarters, MerchantStore destination) {
        Product draft = new Product();
        draft.setMerchantStore(destination);
        draft.setSku(source.getSku());
        draft.setAvailable(false);
        draft.setProductShipeable(source.isProductShipeable());
        draft.setProductLength(convert(source.getProductLength(), headquarters.getSeizeunitcode(), destination.getSeizeunitcode(), "IN", "CM", CENTIMETRES_PER_INCH));
        draft.setProductWidth(convert(source.getProductWidth(), headquarters.getSeizeunitcode(), destination.getSeizeunitcode(), "IN", "CM", CENTIMETRES_PER_INCH));
        draft.setProductHeight(convert(source.getProductHeight(), headquarters.getSeizeunitcode(), destination.getSeizeunitcode(), "IN", "CM", CENTIMETRES_PER_INCH));
        draft.setTaxMeasurementUnit(source.getTaxMeasurementUnit());
        draft.setProductWeight(source.getTaxMeasurementUnit() == Product.TaxMeasurementUnit.FLUID_OUNCES
                ? source.getProductWeight()
                : convert(source.getProductWeight(), headquarters.getWeightunitcode(), destination.getWeightunitcode(), "LB", "KG", KILOGRAMS_PER_POUND));

        ProductAvailability availability = new ProductAvailability(draft, destination);
        draft.getAvailabilities().add(availability);
        ProductPrice price = new ProductPrice();
        price.setDefaultPrice(true);
        price.setProductAvailability(availability);
        availability.getPrices().add(price);

        ProductDescription fallback = source.getDescriptions().stream()
                .filter(description -> description.getLanguage().getId().equals(headquarters.getDefaultLanguage().getId()))
                .findFirst().orElseGet(() -> source.getDescriptions().stream().findFirst().orElse(null));
        for (var language : destination.getLanguages()) {
            ProductDescription translation = source.getDescriptions().stream()
                    .filter(description -> description.getLanguage().getId().equals(language.getId())).findFirst().orElse(fallback);
            ProductDescription description = new ProductDescription();
            description.setProduct(draft);
            description.setLanguage(language);
            description.setName(translation == null ? source.getSku() : StringUtils.defaultIfBlank(translation.getName(), source.getSku()));
            if (translation != null) {
                description.setDescription(translation.getDescription());
                description.setProductHighlight(translation.getProductHighlight());
                description.setMetatagTitle(translation.getMetatagTitle());
                description.setMetatagDescription(translation.getMetatagDescription());
                description.setMetatagKeywords(translation.getMetatagKeywords());
            }
            draft.getDescriptions().add(description);
            ProductPriceDescription priceDescription = new ProductPriceDescription();
            priceDescription.setProductPrice(price);
            priceDescription.setLanguage(language);
            priceDescription.setName(ProductPriceDescription.DEFAULT_PRICE_DESCRIPTION);
            price.getDescriptions().add(priceDescription);
        }
        return draft;
    }

    private BigDecimal convert(BigDecimal value, String source, String target, String larger, String smaller, BigDecimal factor) {
        if (value == null || source == null || target == null || source.equals(target)) {
            return value;
        }
        if (larger.equals(source) && smaller.equals(target)) {
            return value.multiply(factor).setScale(4, RoundingMode.HALF_UP);
        }
        return smaller.equals(source) && larger.equals(target) ? value.divide(factor, 4, RoundingMode.HALF_UP) : value;
    }

    private int copyImages(Product source, Product draft, MerchantStore headquarters) throws ServiceException {
        int unavailable = 0;
        for (ProductImage original : source.getImages()) {
            ProductImage copy = new ProductImage();
            copy.setProduct(draft);
            copy.setDefaultImage(original.isDefaultImage());
            copy.setSortOrder(original.getSortOrder());
            copy.setImageType(original.getImageType());
            copy.setProductImageUrl(original.getProductImageUrl());

            if (original.getImageType() != 0) {
                images.saveOrUpdate(copy);
                continue;
            }
            String name = original.getProductImage();
            if (name == null || name.isBlank() || ".".equals(name) || "..".equals(name)
                    || name.contains("/") || name.contains("\\")) {
                unavailable++;
                continue;
            }
            var file = images.getProductImage(headquarters.getCode(), source.getSku(), name, ProductImageSize.LARGE);
            if (imageMissing(file)) {
                file = images.getProductImage(headquarters.getCode(), source.getSku(), name, ProductImageSize.SMALL);
            }
            if (imageMissing(file)) {
                unavailable++;
                continue;
            }
            copy.setProductImage(name);
            ImageContentFile content = new ImageContentFile();
            content.setFileName(name);
            content.setFileContentType(FileContentType.PRODUCT);
            content.setFile(new ByteArrayInputStream(file.getFile().toByteArray()));
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        try {
                            imageFiles.removeProductImage(copy);
                        } catch (ServiceException exception) {
                            LOGGER.warn("Could not remove copied image after rolling back HQ import for product {}", draft.getId(), exception);
                        }
                    }
                }
            });
            images.addProductImage(draft, copy, content);
        }
        return unavailable;
    }

    private boolean imageMissing(OutputContentFile file) {
        return file == null || file.getFile() == null || file.getFile().size() == 0;
    }

    public record CopyResult(int copied, int skipped, int unavailableImages) {}
}
