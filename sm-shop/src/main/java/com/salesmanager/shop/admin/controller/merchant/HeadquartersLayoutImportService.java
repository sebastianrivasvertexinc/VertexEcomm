package com.salesmanager.shop.admin.controller.merchant;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.catalog.category.CategoryService;
import com.salesmanager.core.business.services.content.ContentService;
import com.salesmanager.core.business.services.search.SearchService;
import com.salesmanager.core.business.utils.CacheUtils;
import com.salesmanager.core.model.catalog.category.Category;
import com.salesmanager.core.model.catalog.category.CategoryDescription;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.relationship.ProductRelationship;
import com.salesmanager.core.model.catalog.product.relationship.ProductRelationshipType;
import com.salesmanager.core.model.common.description.Description;
import com.salesmanager.core.model.content.Content;
import com.salesmanager.core.model.content.ContentDescription;
import com.salesmanager.core.model.content.FileContentType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.shop.admin.controller.products.HeadquartersProductCopyService;
import com.salesmanager.shop.constants.Constants;

@Service
public class HeadquartersLayoutImportService {

    private static final Logger LOGGER = LoggerFactory.getLogger(HeadquartersLayoutImportService.class);

    private final EntityManager entities;
    private final ContentService content;
    private final CategoryService categories;
    private final HeadquartersProductCopyService productCopy;
    private final CacheUtils cache;
    private final SearchService search;

    public HeadquartersLayoutImportService(EntityManager entities, ContentService content, CategoryService categories,
            HeadquartersProductCopyService productCopy, CacheUtils cache, SearchService search) {
        this.entities = entities;
        this.content = content;
        this.categories = categories;
        this.productCopy = productCopy;
        this.cache = cache;
        this.search = search;
    }

    @Transactional(rollbackFor = Exception.class)
    public Result copy(MerchantStore headquarters, int destinationId, String contextPath) throws ServiceException {
        MerchantStore destination = entities.find(MerchantStore.class, destinationId, LockModeType.PESSIMISTIC_WRITE);
        if (destination == null || headquarters.getId().equals(destination.getId())) {
            throw new ServiceException("Select a local store before importing the HQ layout.");
        }

        var assets = new StorefrontAssetCopy(content, headquarters.getCode(), destination.getCode(), contextPath);
        String logo = assets.copy(FileContentType.LOGO, headquarters.getStoreLogo());
        if (logo != null || headquarters.getStoreLogo() == null) {
            destination.setStoreLogo(logo);
        }
        destination.setStoreTemplate(headquarters.getStoreTemplate());
        destination.setContinueshoppingurl(assets.rewrite(headquarters.getContinueshoppingurl()));

        int contentCount = copyContent(headquarters, destination, assets);
        Map<Long, Category> imported = copyCategories(headquarters, destination, assets);
        var layout = copyProductLayout(headquarters, destination, imported);
        refreshStorefront(destination, layout.changedProducts());
        return new Result(contentCount, imported.size(), layout.drafts(), assets.missingCount() + layout.unavailableImages());
    }

    private int copyContent(MerchantStore source, MerchantStore destination, StorefrontAssetCopy assets) throws ServiceException {
        List<Content> sourceContent = storeContent(source);
        Map<String, Content> local = storeContent(destination).stream()
                .collect(Collectors.toMap(Content::getCode, Function.identity()));
        for (Content original : sourceContent) {
            Content target = local.get(original.getCode());
            if (target == null) {
                target = new Content();
                target.setMerchantStore(destination);
                target.setCode(original.getCode());
                entities.persist(target);
            }
            target.setContentType(original.getContentType());
            target.setContentPosition(original.getContentPosition());
            target.setVisible(original.isVisible());
            target.setLinkToMenu(original.isLinkToMenu());
            target.setSortOrder(original.getSortOrder());
            target.setProductGroup(original.getProductGroup());
            Map<Integer, ContentDescription> existing = translations(target.getDescriptions());
            Map<Integer, ContentDescription> sourceLanguages = translations(original.getDescriptions());
            for (Language language : destination.getLanguages()) {
                ContentDescription translation = sourceLanguages.get(language.getId());
                ContentDescription localDescription = existing.get(language.getId());
                if (translation == null && localDescription == null) {
                    translation = fallback(original.getDescriptions(), sourceLanguages, source);
                }
                if (translation == null) {
                    continue;
                }
                if (localDescription == null) {
                    localDescription = new ContentDescription();
                    localDescription.setContent(target);
                    localDescription.setLanguage(language);
                    target.getDescriptions().add(localDescription);
                }
                copyText(translation, localDescription, original.getCode(), assets);
                localDescription.setSeUrl(translation.getSeUrl());
                localDescription.setMetatagTitle(translation.getMetatagTitle());
                localDescription.setMetatagDescription(translation.getMetatagDescription());
                localDescription.setMetatagKeywords(translation.getMetatagKeywords());
            }
        }
        return sourceContent.size();
    }

    private List<Content> storeContent(MerchantStore store) {
        return entities.createQuery("select c from Content c where c.merchantStore.id = :store order by c.id", Content.class)
                .setParameter("store", store.getId()).getResultList();
    }

    private Map<Long, Category> copyCategories(MerchantStore source, MerchantStore destination, StorefrontAssetCopy assets)
            throws ServiceException {
        List<Category> originals = storeCategories(source);
        Map<String, Category> local = storeCategories(destination).stream()
                .collect(Collectors.toMap(Category::getCode, Function.identity()));
        for (Category original : originals) {
            Category target = local.get(original.getCode());
            Category sourceParent = sourceParent(original);
            // Unlink moved categories before reconnecting them in HQ hierarchy order.
            if (target != null && target.getParent() != null
                    && (sourceParent == null || !target.getParent().getCode().equals(sourceParent.getCode()))) {
                categories.addChild(null, target);
            }
        }
        Map<Long, Category> imported = new HashMap<>();
        Set<Long> visiting = new HashSet<>();
        for (Category original : originals) {
            copyCategory(original, source, destination, assets, local, imported, visiting);
        }
        return imported;
    }

    private Category copyCategory(Category original, MerchantStore source, MerchantStore destination, StorefrontAssetCopy assets,
            Map<String, Category> local, Map<Long, Category> imported, Set<Long> visiting) throws ServiceException {
        if (imported.containsKey(original.getId())) {
            return imported.get(original.getId());
        }
        if (!source.getId().equals(original.getMerchantStore().getId()) || !visiting.add(original.getId())) {
            throw new ServiceException("The HQ category hierarchy is invalid.");
        }
        Category sourceParent = sourceParent(original);
        Category parent = sourceParent == null ? null
                : copyCategory(sourceParent, source, destination, assets, local, imported, visiting);
        Category target = local.get(original.getCode());
        if (target == null) {
            target = new Category();
            target.setCode(original.getCode());
            target.setMerchantStore(destination);
        }
        target.setCategoryStatus(original.isCategoryStatus());
        target.setVisible(original.isVisible());
        target.setFeatured(original.isFeatured());
        target.setSortOrder(original.getSortOrder());
        String image = assets.copy(FileContentType.IMAGE, original.getCategoryImage());
        if (image != null || original.getCategoryImage() == null) {
            target.setCategoryImage(image);
        }

        Map<Integer, CategoryDescription> existing = translations(target.getDescriptions());
        Map<Integer, CategoryDescription> sourceLanguages = translations(original.getDescriptions());
        for (Language language : destination.getLanguages()) {
            CategoryDescription translation = sourceLanguages.get(language.getId());
            CategoryDescription localDescription = existing.get(language.getId());
            if (translation == null && localDescription == null) {
                translation = fallback(original.getDescriptions(), sourceLanguages, source);
            }
            if (translation == null) {
                continue;
            }
            if (localDescription == null) {
                localDescription = new CategoryDescription();
                localDescription.setCategory(target);
                localDescription.setLanguage(language);
                target.getDescriptions().add(localDescription);
            }
            copyText(translation, localDescription, original.getCode(), assets);
            localDescription.setSeUrl(translation.getSeUrl());
            localDescription.setCategoryHighlight(translation.getCategoryHighlight());
            localDescription.setMetatagTitle(translation.getMetatagTitle());
            localDescription.setMetatagDescription(translation.getMetatagDescription());
            localDescription.setMetatagKeywords(translation.getMetatagKeywords());
        }
        if (target.getId() == null || !Objects.equals(target.getParent(), parent) || target.getLineage() == null) {
            categories.addChild(parent, target);
        }
        imported.put(original.getId(), target);
        visiting.remove(original.getId());
        return target;
    }

    private Category sourceParent(Category category) {
        Category parent = category.getParent();
        // Treat a legacy category that points to itself as a root in the destination.
        return parent != null && !category.getId().equals(parent.getId()) ? parent : null;
    }

    private List<Category> storeCategories(MerchantStore store) {
        return entities.createQuery("select c from Category c where c.merchantStore.id = :store order by c.id", Category.class)
                .setParameter("store", store.getId()).getResultList();
    }

    private ProductLayout copyProductLayout(MerchantStore source, MerchantStore destination, Map<Long, Category> imported)
            throws ServiceException {
        List<ProductRelationship> groups = storeGroups(source);
        List<Product> sourceProducts = entities.createQuery("""
                select p from Product p left join fetch p.categories
                where p.merchantStore.id = :store
                """, Product.class).setParameter("store", source.getId()).getResultList();
        Set<Long> productIds = sourceProducts.stream().filter(product -> product.getCategories().stream()
                .anyMatch(category -> imported.containsKey(category.getId()))).map(Product::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (ProductRelationship group : groups) {
            Product member = group.getRelatedProduct();
            if (member != null && source.getId().equals(member.getMerchantStore().getId())) {
                productIds.add(member.getId());
            }
        }
        var copied = productIds.isEmpty() ? new HeadquartersProductCopyService.CopyResult(0, 0, 0)
                : productCopy.copy(source, destination.getId(), productIds);

        Map<String, Product> local = new HashMap<>();
        if (!sourceProducts.isEmpty()) {
            List<String> skus = sourceProducts.stream().map(product -> skuKey(product.getSku())).distinct().toList();
            entities.createQuery("""
                    select p from Product p left join fetch p.categories
                    where p.merchantStore.id = :store and lower(p.sku) in :skus order by p.id
                    """, Product.class).setParameter("store", destination.getId()).setParameter("skus", skus)
                    .getResultList().forEach(product -> local.putIfAbsent(skuKey(product.getSku()), product));
        }

        Set<Long> matchedCategories = imported.values().stream().map(Category::getId).collect(Collectors.toSet());
        Set<Product> changed = new LinkedHashSet<>();
        for (Product original : sourceProducts) {
            Product target = local.get(skuKey(original.getSku()));
            if (target == null) {
                continue;
            }
            Set<Category> placements = original.getCategories().stream().map(category -> imported.get(category.getId()))
                    .filter(Objects::nonNull).collect(Collectors.toSet());
            boolean removed = target.getCategories().removeIf(category -> matchedCategories.contains(category.getId())
                    && !placements.contains(category));
            if (target.getCategories().addAll(placements) || removed) {
                changed.add(target);
            }
        }
        copyGroups(groups, source, destination, local);
        return new ProductLayout(copied.copied(), copied.unavailableImages(), changed);
    }

    private void copyGroups(List<ProductRelationship> groups, MerchantStore source, MerchantStore destination,
            Map<String, Product> local) {
        Set<String> codes = groups.stream().map(ProductRelationship::getCode).collect(Collectors.toCollection(HashSet::new));
        codes.add(ProductRelationshipType.FEATURED_ITEM.name());
        storeGroups(destination).stream().filter(group -> codes.contains(group.getCode())).forEach(entities::remove);
        Set<GroupMember> imported = new HashSet<>();
        for (ProductRelationship original : groups) {
            Product member = original.getRelatedProduct();
            Product localMember = member == null ? null : local.get(skuKey(member.getSku()));
            if (member != null && (!source.getId().equals(member.getMerchantStore().getId()) || localMember == null)) {
                continue;
            }
            if (!imported.add(new GroupMember(original.getCode(), localMember == null ? null : localMember.getId()))) {
                continue;
            }
            ProductRelationship target = new ProductRelationship();
            target.setStore(destination);
            target.setCode(original.getCode());
            target.setRelatedProduct(localMember);
            target.setActive(original.isActive());
            target.setFeaturedOrder(original.getFeaturedOrder());
            entities.persist(target);
        }
    }

    private List<ProductRelationship> storeGroups(MerchantStore store) {
        return entities.createQuery("""
                select r from ProductRelationship r left join fetch r.relatedProduct
                where r.store.id = :store and r.product is null and r.code is not null
                order by r.featuredOrder nulls last, r.id
                """, ProductRelationship.class).setParameter("store", store.getId()).getResultList();
    }

    private void refreshStorefront(MerchantStore store, Set<Product> changed) {
        List<Long> categoryIds = store.isUseCache() ? storeCategories(store).stream().map(Category::getId).toList() : List.of();
        Set<String> cacheKeys = new HashSet<>();
        if (store.isUseCache()) {
            String prefix = store.getId() + "_";
            for (Language language : store.getLanguages()) {
                String suffix = "-" + language.getCode();
                cacheKeys.add(prefix + Constants.CONTENT_CACHE_KEY + suffix);
                cacheKeys.add(prefix + Constants.CONTENT_PAGE_CACHE_KEY + suffix);
                cacheKeys.add(prefix + Constants.CATEGORIES_CACHE_KEY + suffix);
                categoryIds.forEach(id -> cacheKeys.add(prefix + id + "_" + Constants.SUBCATEGORIES_CACHE_KEY + suffix));
            }
        }
        List<Product> reindex = new ArrayList<>();
        for (Product product : changed) {
            if (product.isAvailable()) {
                product.getDescriptions().size();
                product.getCategories().forEach(Category::getCode);
                product.getAvailabilities().forEach(availability -> availability.getPrices().size());
                reindex.add(product);
            }
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (String key : cacheKeys) {
                    try {
                        cache.removeFromCache(key);
                    } catch (Exception failure) {
                        LOGGER.warn("Could not clear storefront cache {}", key, failure);
                    }
                }
                for (Product product : reindex) {
                    try {
                        search.index(store, product);
                    } catch (ServiceException | RuntimeException failure) {
                        LOGGER.warn("Could not index storefront product {}", product.getId(), failure);
                    }
                }
            }
        });
    }

    private static <T extends Description> Map<Integer, T> translations(Collection<T> descriptions) {
        return descriptions.stream().collect(Collectors.toMap(description -> description.getLanguage().getId(), Function.identity()));
    }

    private static <T extends Description> T fallback(Collection<T> descriptions, Map<Integer, T> translations, MerchantStore source) {
        T defaultTranslation = translations.get(source.getDefaultLanguage().getId());
        return defaultTranslation != null ? defaultTranslation
                : descriptions.stream().min(java.util.Comparator.comparing(description -> description.getLanguage().getId())).orElse(null);
    }

    private static void copyText(Description source, Description target, String code, StorefrontAssetCopy assets) throws ServiceException {
        target.setName(StringUtils.defaultIfBlank(source.getName(), StringUtils.defaultIfBlank(target.getName(), code)));
        target.setTitle(source.getTitle());
        target.setDescription(assets.rewrite(source.getDescription()));
    }

    private static String skuKey(String sku) {
        return sku.toLowerCase(Locale.ROOT);
    }

    private record GroupMember(String code, Long productId) {}
    private record ProductLayout(int drafts, int unavailableImages, Set<Product> changedProducts) {}
    public record Result(int content, int categories, int drafts, int unavailableAssets) {}
}
