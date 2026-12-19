package com.salesmanager.core.business.services.catalog.product.availability;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.repositories.catalog.product.availability.ProductAvailabilityRepository;
import com.salesmanager.core.business.repositories.catalog.product.availability.ProductAvailabilityRepository.Stock;
import com.salesmanager.core.constants.SchemaConstant;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductStockService {

    private final ProductAvailabilityRepository availability;

    public ProductStockService(ProductAvailabilityRepository availability) {
        this.availability = availability;
    }

    public boolean usesHeadquartersStock(Product product, MerchantStore storefront) {
        return !product.isProductVirtual() && !MerchantStore.DEFAULT_STORE.equals(storefront.getCode());
    }

    public int availableQuantity(Product product) {
        Stock stock = stock(product);
        return stock == null || stock.getQuantity() == null ? 0 : Math.max(0, stock.getQuantity());
    }

    public void checkCartStock(Collection<ShoppingCartItem> items) throws ServiceException {
        if (items == null) {
            return;
        }
        Map<Product, Long> quantities = new LinkedHashMap<>();
        for (ShoppingCartItem item : items) {
            Integer quantity = item.getQuantity();
            if (item.getProduct() == null || quantity == null || quantity <= 0) {
                throw insufficientStock();
            }
            quantities.merge(item.getProduct(), quantity.longValue(), Long::sum);
        }
        for (var entry : quantities.entrySet()) {
            requireQuantity(entry.getKey(), entry.getValue());
        }
    }

    public void requireQuantity(Product product, long quantity) throws ServiceException {
        if (quantity <= 0 || quantity > availableQuantity(product)) {
            throw insufficientStock();
        }
    }

    @Transactional(rollbackFor = ServiceException.class)
    public void deduct(Map<Product, Long> quantities) throws ServiceException {
        Map<Long, Long> byInventoryId = new TreeMap<>();
        for (var entry : quantities.entrySet()) {
            Stock stock = stock(entry.getKey());
            if (stock == null || entry.getValue() <= 0) {
                throw insufficientStock();
            }
            byInventoryId.merge(stock.getId(), entry.getValue(), Long::sum);
        }
        for (var entry : byInventoryId.entrySet()) {
            long quantity = entry.getValue();
            if (quantity > Integer.MAX_VALUE || availability.deductStock(entry.getKey(), (int) quantity) != 1) {
                throw insufficientStock();
            }
        }
    }

    private Stock stock(Product product) {
        String storeCode = product.isProductVirtual() ? product.getMerchantStore().getCode() : MerchantStore.DEFAULT_STORE;
        return availability.findStock(storeCode, product.getSku(), product.isProductVirtual(), SchemaConstant.ALL_REGIONS,
                PageRequest.of(0, 1)).stream().findFirst().orElse(null);
    }

    private static ServiceException insufficientStock() {
        return new ServiceException(ServiceException.EXCEPTION_INVENTORY_MISMATCH,
                "There is not enough stock for the requested quantity.", "message.cart.stock.unavailable");
    }
}
