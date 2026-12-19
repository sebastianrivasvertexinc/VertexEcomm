package com.salesmanager.core.business.repositories.catalog.product.availability;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.salesmanager.core.model.catalog.product.availability.ProductAvailability;

public interface ProductAvailabilityRepository extends JpaRepository<ProductAvailability, Long> {

  interface Stock {
    Long getId();
    Integer getQuantity();
  }

  @Query("""
      select a.id as id, a.productQuantity as quantity
      from ProductAvailability a join a.product p left join a.merchantStore inventoryStore
      where p.merchantStore.code = :storeCode and p.sku = :sku and p.productVirtual = :virtual
        and a.region = :region and (inventoryStore.id is null or inventoryStore.id = p.merchantStore.id)
      order by a.id
      """)
  List<Stock> findStock(@Param("storeCode") String storeCode, @Param("sku") String sku,
      @Param("virtual") boolean virtual, @Param("region") String region, Pageable page);

  @Modifying
  @Query("""
      update ProductAvailability a set a.productQuantity = a.productQuantity - :quantity
      where a.id = :id and a.productQuantity >= :quantity
      """)
  int deductStock(@Param("id") Long id, @Param("quantity") int quantity);
  
  @Query("select count(distinct p) from ProductAvailability as p where p.product.id=?1")
  int count(Long productId);
  
  @Query(value = "select distinct p from ProductAvailability p "
      + "left join fetch p.merchantStore pm "
      + "left join fetch p.prices pp "
      + "left join fetch pp.descriptions ppd "
      + "join fetch p.product ppr "
      + "join fetch ppr.merchantStore pprm "
      + "where p.id=?1 ")
  ProductAvailability getById(Long availabilityId);
  
  @Query(value = "select distinct p from ProductAvailability p "
      + "left join fetch p.merchantStore pm "
      + "left join fetch p.prices pp "
      + "left join fetch pp.descriptions ppd "
      + "join fetch p.product ppr "
      + "join fetch ppr.merchantStore pprm "
      + "where p.id=?1 "
      + "and pprm.id=?2")
  ProductAvailability getById(Long availabilityId, int merchantId);
  
  @Query(value = "select distinct p from ProductAvailability p "
      + "left join fetch p.merchantStore pm "
      + "left join fetch p.prices pp "
      + "left join fetch pp.descriptions ppd "
      + "join fetch p.product ppr "
      + "join fetch ppr.merchantStore pprm "
      + "where ppr.id=?1 "
      + "and pm.code=?2")
  ProductAvailability getByStore(Long productId, String store);
  
  @Query(value = "select distinct p from ProductAvailability p "
      + "left join fetch p.merchantStore pm "
      + "left join fetch p.prices pp "
      + "left join fetch pp.descriptions ppd "
      + "join fetch p.product ppr "
      + "join fetch ppr.merchantStore pprm "
      + "where ppr.id=?1 "
      + "and p.id=?2")
  ProductAvailability getByStore(Long productId, Long inventory);

}
