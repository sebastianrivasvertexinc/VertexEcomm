package com.salesmanager.core.business.repositories.catalog.category;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.PagingAndSortingRepository;
import com.salesmanager.core.model.catalog.category.Category;

public interface PageableCategoryRepository extends PagingAndSortingRepository<Category, Long> {
  
	
  @Query("""
      select c.id from Category c
      where c.merchantStore.id = :storeId and c.depth >= :depth
        and exists (
          select cd.id from CategoryDescription cd
          where cd.category = c and cd.language.id = :languageId
            and (:name is null or cd.name like %:name%)
        )
      order by c.lineage, c.sortOrder, c.id
      """)
  Page<Long> findPageIdsByStore(@Param("storeId") Integer storeId, @Param("languageId") Integer languageId,
      @Param("name") String name, @Param("depth") int depth, Pageable pageable);

  

}
