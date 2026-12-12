package com.salesmanager.shop.admin.controller.products;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.catalog.category.CategoryService;
import com.salesmanager.core.business.services.search.SearchService;
import com.salesmanager.core.business.utils.CacheUtils;
import com.salesmanager.core.model.catalog.category.Category;
import com.salesmanager.core.model.catalog.category.CategoryDescription;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.price.ProductPrice;
import com.salesmanager.core.model.catalog.product.relationship.ProductRelationship;
import com.salesmanager.core.model.catalog.product.relationship.ProductRelationshipType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.shop.mapper.catalog.PersistableProductDefinitionMapper;
import com.salesmanager.shop.model.catalog.product.ProductDescription;
import com.salesmanager.shop.model.catalog.product.product.definition.PersistableProductDefinition;
import com.salesmanager.shop.utils.ImageFilePath;
import com.salesmanager.shop.constants.Constants;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StorefrontEditorService {
    private static final Logger LOGGER = LoggerFactory.getLogger(StorefrontEditorService.class);
    private static final int PAGE_SIZE = 24;
    private static final String PLAIN_NAME = "[^<>\\p{Cntrl}]+";
    private static final String FEATURED = ProductRelationshipType.FEATURED_ITEM.name();
    private static final Comparator<ProductRelationship> FEATURED_ORDER =
            Comparator.comparing(ProductRelationship::getFeaturedOrder, Comparator.nullsLast(Integer::compareTo))
                    .thenComparing(relationship -> relationship.getRelatedProduct().getSortOrder(),
                            Comparator.nullsLast(Integer::compareTo))
                    .thenComparing(ProductRelationship::getId);

    public record Card(String id, String name, String sku, BigDecimal price, String image,
                       boolean available, List<String> categoryIds) {}
    public record CategoryCard(String id, String name, String parentId, long productCount) {}
    public record Layout(String currency, List<CategoryCard> categories, List<Card> featured) {}
    public record ProductPage(List<Card> products, boolean more) {}
    public record CategoryDraft(@NotBlank @Pattern(regexp = "category-[0-9]+") String key,
                                @NotBlank @Size(max = 120) @Pattern(regexp = PLAIN_NAME) String name, @Size(max = 40) String parent) {}
    public record ProductDraft(@NotBlank @Pattern(regexp = "product-[0-9]+") String key,
                               @NotBlank @Size(max = 120) @Pattern(regexp = PLAIN_NAME) String name,
                               @NotBlank @Pattern(regexp = "[A-Za-z0-9_]{1,40}") String sku,
                               @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal price,
                               @PositiveOrZero int quantity, boolean available) {}
    public record Placement(@NotBlank @Size(max = 40) String category, @NotBlank @Size(max = 40) String product,
                            boolean wasPlaced, boolean placed) {}
    public record Publish(@Size(max = 1000) List<@NotBlank @Size(max = 40) String> beforeFeatured,
                          @Size(max = 1000) List<@NotBlank @Size(max = 40) String> featured,
                          @NotNull @Size(max = 100) List<@NotNull @Valid CategoryDraft> categories,
                          @NotNull @Size(max = 100) List<@NotNull @Valid ProductDraft> products,
                          @NotNull @Size(max = 1000) List<@NotNull @Valid Placement> placements,
                          @NotNull @Size(max = 100) List<@NotBlank @Size(max = 40) String> removedCategories) {}

    private final EntityManager entities;
    private final CategoryService categories;
    private final PersistableProductDefinitionMapper productMapper;
    private final ImageFilePath images;
    private final SearchService search;
    private final CacheUtils cache;

    public StorefrontEditorService(EntityManager entities, CategoryService categories,
                                  PersistableProductDefinitionMapper productMapper, @Qualifier("img") ImageFilePath images,
                                  @Qualifier("productSearchService") SearchService search, CacheUtils cache) {
        this.entities = entities;
        this.categories = categories;
        this.productMapper = productMapper;
        this.images = images;
        this.search = search;
        this.cache = cache;
    }

    @Transactional(readOnly = true)
    public Layout layout(MerchantStore store, Language language) {
        Map<Long, Long> counts = new HashMap<>();
        entities.createQuery("""
                select c.id, count(p.id) from Product p join p.categories c
                where c.merchantStore.id = :store group by c.id
                """, Object[].class).setParameter("store", store.getId()).getResultList()
                .forEach(row -> counts.put((Long) row[0], (Long) row[1]));
        List<CategoryCard> categoryCards = entities.createQuery("""
                select distinct c from Category c left join fetch c.descriptions
                where c.merchantStore.id = :store
                """, Category.class).setParameter("store", store.getId()).getResultList().stream()
                .map(category -> new CategoryCard(category.getId().toString(), categoryName(category, language, store),
                        category.getParent() == null ? null : category.getParent().getId().toString(),
                        counts.getOrDefault(category.getId(), 0L)))
                .sorted(Comparator.comparing(CategoryCard::name, String.CASE_INSENSITIVE_ORDER)).toList();
        List<Card> cards = featured(store).stream().map(ProductRelationship::getRelatedProduct)
                .distinct().map(product -> card(product, store, language)).toList();
        return new Layout(store.getCurrency().getCode(), categoryCards, cards);
    }

    @Transactional(readOnly = true)
    public ProductPage products(MerchantStore store, Language language, String query, int offset, Long categoryId) {
        if (offset < 0 || query.length() > 120) {
            throw badRequest("Invalid product search.");
        }
        if (categoryId != null) {
            category(store, categoryId.toString());
        }
        var results = entities.createQuery("""
                select p from Product p
                where p.merchantStore.id = :store
                  and (locate(:query, lower(p.sku)) > 0 or exists (
                    select d.id from ProductDescription d where d.product = p and locate(:query, lower(d.name)) > 0))
                """ + (categoryId == null ? " order by p.auditSection.dateCreated desc nulls last, p.id desc"
                : " and :category member of p.categories order by p.id"), Product.class)
                .setParameter("store", store.getId()).setParameter("query", query.strip().toLowerCase(Locale.ROOT))
                .setFirstResult(offset).setMaxResults(PAGE_SIZE + 1);
        if (categoryId != null) {
            results.setParameter("category", entities.getReference(Category.class, categoryId));
        }
        List<Product> products = results.getResultList();
        return new ProductPage(products.stream().limit(PAGE_SIZE).map(product -> card(product, store, language)).toList(),
                products.size() > PAGE_SIZE);
    }

    @Transactional(rollbackFor = ServiceException.class)
    public Layout publish(MerchantStore store, Language language, Publish changes) throws ServiceException {
        MerchantStore currentStore = entities.find(MerchantStore.class, store.getId(), LockModeType.PESSIMISTIC_WRITE);
        if (currentStore == null) {
            throw badRequest("The current store is unavailable.");
        }
        List<ProductRelationship> featured = featured(currentStore);
        if ((changes.beforeFeatured() == null) != (changes.featured() == null)) {
            throw badRequest("The homepage layout is incomplete.");
        }
        if (changes.featured() != null && !changes.beforeFeatured().equals(featured.stream()
                .map(relationship -> relationship.getRelatedProduct().getId().toString()).distinct().toList())) {
            throw conflict("The homepage changed since you opened the editor. Revert to the published layout and try again.");
        }

        Set<Long> changedCategories = new HashSet<>();
        Map<String, Category> categoryDrafts = new HashMap<>();
        for (CategoryDraft draft : changes.categories()) {
            if (categoryDrafts.containsKey(draft.key())) {
                throw badRequest("A category draft appears more than once.");
            }
            Category parent = draft.parent() == null || draft.parent().isBlank() ? null
                    : resolveCategory(currentStore, categoryDrafts, draft.parent());
            Category category = createCategory(currentStore, language, draft.name().strip(), parent);
            categoryDrafts.put(draft.key(), category);
            markCategory(category, changedCategories);
        }
        Map<String, Product> productDrafts = new HashMap<>();
        Set<Product> reindex = new LinkedHashSet<>();
        for (ProductDraft draft : changes.products()) {
            if (productDrafts.containsKey(draft.key())) {
                throw badRequest("A product draft appears more than once.");
            }
            Product product = createProduct(currentStore, language, draft);
            productDrafts.put(draft.key(), product);
            reindex.add(product);
        }
        for (Placement placement : changes.placements()) {
            Product product = resolveProduct(currentStore, productDrafts, placement.product());
            Category category = resolveCategory(currentStore, categoryDrafts, placement.category());
            Category current = product.getCategories().stream()
                    .filter(existing -> existing.getId().equals(category.getId())).findFirst().orElse(null);
            if ((current != null) != placement.wasPlaced()) {
                throw conflict("A category placement changed since you opened the editor. Revert and try again.");
            }
            if (placement.placed() && current == null) {
                product.getCategories().add(category);
                reindex.add(product);
                markCategory(category, changedCategories);
            } else if (!placement.placed() && current != null) {
                product.getCategories().remove(current);
                reindex.add(product);
                markCategory(category, changedCategories);
            }
        }
        for (String id : new LinkedHashSet<>(changes.removedCategories())) {
            Category category = category(currentStore, id);
            if (entities.createQuery("select count(c.id) from Category c where c.parent.id = :id", Long.class)
                    .setParameter("id", category.getId()).getSingleResult() > 0
                    || entities.createQuery("select count(p.id) from Product p where :category member of p.categories", Long.class)
                    .setParameter("category", category).getSingleResult() > 0) {
                throw conflict("Only empty categories with no subcategories can be removed.");
            }
            markCategory(category, changedCategories);
            entities.remove(category);
        }
        if (changes.featured() != null) {
            publishFeatured(currentStore, featured, changes.featured(), productDrafts);
        }
        entities.flush();
        if (!reindex.isEmpty() || !changedCategories.isEmpty()) {
            // The async indexer reads these collections after the persistence transaction closes.
            reindex.forEach(product -> {
                product.getDescriptions().size();
                product.getCategories().forEach(Category::getCode);
                product.getAvailabilities().forEach(availability -> availability.getPrices().size());
            });
            Set<String> cacheKeys = new HashSet<>();
            if (currentStore.isUseCache() && !changedCategories.isEmpty()) {
                String prefix = currentStore.getId() + "_";
                for (Language translation : languages(currentStore, language)) {
                    cacheKeys.add(prefix + Constants.CATEGORIES_CACHE_KEY + "-" + translation.getCode());
                    changedCategories.forEach(id -> cacheKeys.add(prefix + id + "_"
                            + Constants.SUBCATEGORIES_CACHE_KEY + "-" + translation.getCode()));
                }
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    for (String key : cacheKeys) {
                        try {
                            cache.removeFromCache(key);
                        } catch (Exception failure) {
                            LOGGER.error("Could not refresh storefront category cache {}", key, failure);
                        }
                    }
                    reindex.forEach(product -> {
                        try {
                            search.index(currentStore, product);
                        } catch (ServiceException | RuntimeException failure) {
                            LOGGER.error("Could not queue search indexing for product {}", product.getId(), failure);
                        }
                    });
                }
            });
        }
        return layout(currentStore, language);
    }

    private static void markCategory(Category category, Set<Long> changed) {
        while (category != null && changed.add(category.getId())) {
            category = category.getParent();
        }
    }

    private void publishFeatured(MerchantStore store, List<ProductRelationship> existing, List<String> order,
                                 Map<String, Product> drafts) {
        Map<Long, ProductRelationship> remaining = new HashMap<>();
        for (ProductRelationship relationship : existing) {
            if (remaining.putIfAbsent(relationship.getRelatedProduct().getId(), relationship) != null) {
                entities.remove(relationship);
            }
        }
        Set<Long> seen = new HashSet<>();
        for (int position = 0; position < order.size(); position++) {
            Product product = resolveProduct(store, drafts, order.get(position));
            if (!seen.add(product.getId())) {
                throw badRequest("A product can only appear once on the homepage.");
            }
            ProductRelationship relationship = remaining.remove(product.getId());
            if (relationship == null) {
                if (!available(product)) {
                    throw badRequest(product.getSku() + " must be available before it can be featured.");
                }
                relationship = new ProductRelationship();
                relationship.setCode(FEATURED);
                relationship.setStore(store);
                relationship.setRelatedProduct(product);
                entities.persist(relationship);
            }
            relationship.setFeaturedOrder(position);
        }
        remaining.values().forEach(entities::remove);
    }

    private List<ProductRelationship> featured(MerchantStore store) {
        return entities.createQuery("""
                select r from ProductRelationship r join fetch r.relatedProduct
                where r.store.id = :store and r.code = :code and r.product is null
                  and r.relatedProduct.merchantStore.id = :store
                """, ProductRelationship.class).setParameter("store", store.getId()).setParameter("code", FEATURED)
                .getResultList().stream().sorted(FEATURED_ORDER).toList();
    }

    private Category createCategory(MerchantStore store, Language language, String name, Category parent) throws ServiceException {
        String code = slug(name);
        if (entities.createQuery("select count(c.id) from Category c where c.merchantStore.id = :store and lower(c.code) = :code",
                        Long.class).setParameter("store", store.getId()).setParameter("code", code).getSingleResult() > 0) {
            throw conflict("A category with that name or code already exists.");
        }
        Category category = new Category();
        category.setCode(code);
        category.setVisible(true);
        category.setCategoryStatus(true);
        category.setMerchantStore(store);
        for (Language translation : languages(store, language)) {
            CategoryDescription description = new CategoryDescription();
            description.setCategory(category);
            description.setLanguage(translation);
            description.setName(name);
            description.setSeUrl(code);
            category.getDescriptions().add(description);
        }
        categories.addChild(parent, category);
        return category;
    }

    private Product createProduct(MerchantStore store, Language language, ProductDraft draft) {
        if (entities.createQuery("select count(p.id) from Product p where p.merchantStore.id = :store and lower(p.sku) = :sku",
                        Long.class).setParameter("store", store.getId()).setParameter("sku", draft.sku().toLowerCase(Locale.ROOT))
                .getSingleResult() > 0) {
            throw conflict("That SKU is already in use.");
        }
        var definition = new PersistableProductDefinition();
        definition.setIdentifier(draft.sku());
        definition.setPrice(draft.price());
        definition.setQuantity(draft.quantity());
        definition.setVisible(draft.available());
        definition.setVirtual(false);
        for (Language translation : languages(store, language)) {
            var description = new ProductDescription();
            description.setLanguage(translation.getCode());
            description.setName(draft.name().strip());
            description.setFriendlyUrl(draft.sku().toLowerCase(Locale.ROOT).replace('_', '-'));
            definition.getDescriptions().add(description);
        }
        Product product = productMapper.merge(definition, new Product(), store, language);
        entities.persist(product);
        return product;
    }

    private List<Language> languages(MerchantStore store, Language current) {
        var languages = new LinkedHashSet<>(store.getLanguages());
        languages.add(store.getDefaultLanguage());
        languages.add(current);
        return languages.stream().filter(Objects::nonNull).toList();
    }

    private Category resolveCategory(MerchantStore store, Map<String, Category> drafts, String key) {
        Category draft = drafts.get(key);
        return draft == null ? category(store, key) : draft;
    }

    private Category category(MerchantStore store, String key) {
        Category category = entities.find(Category.class, id(key));
        if (category == null || !store.getId().equals(category.getMerchantStore().getId())) {
            throw badRequest("A category is unavailable in this store.");
        }
        return category;
    }

    private Product resolveProduct(MerchantStore store, Map<String, Product> drafts, String key) {
        Product product = drafts.get(key);
        if (product == null) {
            product = entities.find(Product.class, id(key));
        }
        if (product == null || !store.getId().equals(product.getMerchantStore().getId())) {
            throw badRequest("A product is unavailable in this store.");
        }
        return product;
    }

    private Card card(Product product, MerchantStore store, Language language) {
        String name = product.getDescriptions().stream().filter(description -> StringUtils.isNotBlank(description.getName()))
                .min(Comparator.comparingInt(description -> languagePriority(description.getLanguage(), language, store)))
                .map(com.salesmanager.core.model.catalog.product.description.ProductDescription::getName)
                .orElse(product.getSku());
        BigDecimal price = product.getAvailabilities().stream().flatMap(availability -> availability.getPrices().stream())
                .filter(ProductPrice::isDefaultPrice).findFirst().map(ProductPrice::getProductPriceAmount).orElse(null);
        var image = product.getProductImage();
        String imagePath = image == null || image.getProductImage() == null ? null
                : images.getContextPath() + images.buildProductImageUtils(store, product, image.getProductImage());
        List<String> categoryIds = product.getCategories().stream().map(category -> category.getId().toString()).toList();
        return new Card(product.getId().toString(), name, product.getSku(), price, imagePath, available(product), categoryIds);
    }

    private String categoryName(Category category, Language language, MerchantStore store) {
        return category.getDescriptions().stream().filter(description -> StringUtils.isNotBlank(description.getName()))
                .min(Comparator.comparingInt(description -> languagePriority(description.getLanguage(), language, store)))
                .map(CategoryDescription::getName).orElse(category.getCode());
    }

    private int languagePriority(Language candidate, Language language, MerchantStore store) {
        return candidate.equals(language) ? 0 : candidate.equals(store.getDefaultLanguage()) ? 1 : 2;
    }

    private static boolean available(Product product) {
        return product.isAvailable() && (product.getDateAvailable() == null || !product.getDateAvailable().after(new Date()));
    }

    private static long id(String key) {
        try {
            return Long.parseLong(key);
        } catch (NumberFormatException invalid) {
            throw badRequest("A product or category reference is invalid.");
        }
    }

    private static String slug(String name) {
        String slug = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (slug.isEmpty()) {
            return "category-" + UUID.randomUUID().toString().substring(0, 8);
        }
        return slug.substring(0, Math.min(100, slug.length()));
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
