package com.salesmanager.core.business.services.merchant;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import jakarta.inject.Inject;

import org.jsoup.helper.Validate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.repositories.merchant.MerchantRepository;
import com.salesmanager.core.business.repositories.merchant.PageableMerchantRepository;
import com.salesmanager.core.business.services.catalog.product.type.ProductTypeService;
import com.salesmanager.core.business.services.common.generic.SalesManagerEntityServiceImpl;
import com.salesmanager.core.business.services.system.EmailService;
import com.salesmanager.core.model.common.GenericEntityList;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.merchant.MerchantStoreCriteria;

@Service("merchantService")
public class MerchantStoreServiceImpl extends SalesManagerEntityServiceImpl<Integer, MerchantStore>
		implements MerchantStoreService {

	@Inject
	protected ProductTypeService productTypeService;

	@Autowired
	private PageableMerchantRepository pageableMerchantRepository;

	@Inject
	private EmailService emailService;

	private MerchantRepository merchantRepository;

	@Inject
	public MerchantStoreServiceImpl(MerchantRepository merchantRepository) {
		super(merchantRepository);
		this.merchantRepository = merchantRepository;
	}

	@Override
	@Transactional(rollbackFor = ServiceException.class)
	public void saveOrUpdate(MerchantStore store) throws ServiceException {
		save(store);
	}

	@Override
	@Transactional(rollbackFor = ServiceException.class)
	public void create(MerchantStore store) throws ServiceException {
		save(store);
	}

	@Override
	@Transactional(rollbackFor = ServiceException.class)
	public void save(MerchantStore store) throws ServiceException {
		boolean creating = store.getId() == null;
		if (store.isHeadquarters()) {
			if (store.getCountry() == null || store.getCountry().getId() == null) {
				throw new ServiceException("A headquarters store requires a saved country.");
			}
			MerchantStore assigned = headquartersInCountry(findHeadquarters(), store);
			if (assigned != null && !Objects.equals(assigned.getId(), store.getId())) {
				throw new ServiceException("This country already has a headquarters store.");
			}
		}
		store.updateHeadquartersCountry();
		super.save(store);
		if (creating) {
			emailService.setEmailDeliveryEnabled(store, false);
		}
	}

	@Override
	@Transactional(rollbackFor = ServiceException.class)
	public void delete(MerchantStore store) throws ServiceException {
		emailService.deleteEmailDeliveryPreference(store);
		super.delete(store);
	}

	@Override
	/**
	 * cache moved in facades
	 */
	//@Cacheable(value = "store")
	public MerchantStore getByCode(String code) throws ServiceException {
		return merchantRepository.findByCode(code);
	}

	@Override
	public MerchantStore findByIdWithDetails(int id) {
		return merchantRepository.getById(id);
	}

	@Override
	public boolean existByCode(String code) {
		return merchantRepository.existsByCode(code);
	}

	@Override
	public List<MerchantStore> findHeadquarters() {
		return merchantRepository.findHeadquarters();
	}

	@Override
	public MerchantStore getHeadquarters(MerchantStore store) throws ServiceException {
		List<MerchantStore> headquarters = findHeadquarters();
		if (headquarters.isEmpty()) {
			return store.getParent() == null ? store : getParent(store.getCode());
		}
		MerchantStore localHeadquarters = headquartersInCountry(headquarters, store);
		if (localHeadquarters != null) {
			return localHeadquarters;
		}
		if (store.getParent() != null) {
			MerchantStore parentHeadquarters = headquartersInCountry(headquarters, getParent(store.getCode()));
			if (parentHeadquarters != null) {
				return parentHeadquarters;
			}
		}
		if (headquarters.size() == 1) {
			return headquarters.getFirst();
		}
		throw new ServiceException("No headquarters matches the storefront or parent store country. "
				+ "Choose a named headquarters store in the O Series address map.");
	}

	private MerchantStore headquartersInCountry(List<MerchantStore> headquarters, MerchantStore store) {
		if (store.getCountry() == null) {
			return null;
		}
		Integer countryId = store.getCountry().getId();
		return headquarters.stream()
				.filter(candidate -> candidate.getCountry().getId().equals(countryId))
				.findFirst()
				.orElse(null);
	}

	@Override
	@Transactional(rollbackFor = ServiceException.class)
	public void linkToHeadquarters(int storeId) throws ServiceException {
		// Lock the shared headquarters first to serialize new links for the same country.
		MerchantStore headquarters = merchantRepository.findByCodeForUpdate(MerchantStore.DEFAULT_STORE)
				.orElseThrow(() -> new ServiceException("message.store.hqLink.unavailable"));
		if (headquarters.getId().equals(storeId) || headquarters.getParent() != null) {
			throw new ServiceException("message.store.hqLink.invalid");
		}
		MerchantStore local = merchantRepository.findByIdForUpdate(storeId)
				.orElseThrow(() -> new ServiceException("message.store.hqLink.notFound"));
		MerchantStore currentParent = local.getParent();
		if (currentParent != null) {
			if (headquarters.getId().equals(currentParent.getId())) {
				return;
			}
			throw new ServiceException("message.store.hqLink.alreadyAssigned");
		}
		if (local.getCountry() == null || local.getCountry().getIsoCode() == null) {
			throw new ServiceException("message.store.hqLink.countryRequired");
		}
		if (!findLocalStores(headquarters.getCode(), local.getCountry().getIsoCode()).isEmpty()) {
			throw new ServiceException("message.store.hqLink.countryAssigned");
		}
		local.setParent(headquarters);
	}

	@Override
	public List<MerchantStore> findLocalStores(String parentCode, String countryCode) {
		return merchantRepository.findLocalStores(parentCode, countryCode);
	}

	@Override
	public GenericEntityList<MerchantStore> getByCriteria(MerchantStoreCriteria criteria) throws ServiceException {
		return merchantRepository.listByCriteria(criteria);
	}

	@Override
	public Page<MerchantStore> listChildren(String code, int page, int count) throws ServiceException {
		Pageable pageRequest = PageRequest.of(page, count);
		return pageableMerchantRepository.listByStore(code, pageRequest);
	}

	@Override
	public Page<MerchantStore> listAll(Optional<String> storeName, int page, int count) throws ServiceException {
		String store = null;
		if (storeName != null && storeName.isPresent()) {
			store = storeName.get();
		}
		Pageable pageRequest = PageRequest.of(page, count);
		return pageableMerchantRepository.listAll(store, pageRequest);

	}

	@Override
	public List<MerchantStore> findAllStoreCodeNameEmail() throws ServiceException {
		return merchantRepository.findAllStoreCodeNameEmail();
	}

	@Override
	public Page<MerchantStore> listAllRetailers(Optional<String> storeName, int page, int count)
			throws ServiceException {
		String store = null;
		if (storeName != null && storeName.isPresent()) {
			store = storeName.get();
		}
		Pageable pageRequest = PageRequest.of(page, count);
		return pageableMerchantRepository.listAllRetailers(store, pageRequest);

	}

	@Override
	public List<MerchantStore> findAllStoreNames() throws ServiceException {
		return merchantRepository.findAllStoreNames();
	}

	@Override
	public MerchantStore getParent(String code) throws ServiceException {
		Validate.notNull(code, "MerchantStore code cannot be null");

		
		//get it
		MerchantStore storeModel = this.getByCode(code);
		
		if(storeModel == null) {
			throw new ServiceException("Store with code [" + code + "] is not found");
		}
		
		if(storeModel.isRetailer() != null && storeModel.isRetailer() && storeModel.getParent() == null) {
			return storeModel;
		}
		
		if(storeModel.getParent() == null) {
			return storeModel;
		}
	
		return merchantRepository.getById(storeModel.getParent().getId());
	}


	@Override
	public List<MerchantStore> findAllStoreNames(String code) throws ServiceException {
		return merchantRepository.findAllStoreNames(code);
	}

	/**
	 * Store might be alone (known as retailer)
	 * A retailer can have multiple child attached
	 * 
	 * This method from a store code is able to retrieve parent and childs.
	 * Method can also filter on storeName
	 */
	@Override
	public Page<MerchantStore> listByGroup(Optional<String> storeName, String code, int page, int count) throws ServiceException {
		
		String name = null;
		if (storeName != null && storeName.isPresent()) {
			name = storeName.get();
		}

		
		MerchantStore store = getByCode(code);//if exist
		Optional<Integer> id = Optional.ofNullable(store.getId());

		
		Pageable pageRequest = PageRequest.of(page, count);


		return pageableMerchantRepository.listByGroup(code, id.get(), name, pageRequest);
		
		
	}

	@Override
	public boolean isStoreInGroup(String code) throws ServiceException{
		
		MerchantStore store = getByCode(code);//if exist
		Optional<Integer> id = Optional.ofNullable(store.getId());
		
		List<MerchantStore> stores = merchantRepository.listByGroup(code, id.get());
		
		
		return stores.size() > 0;
	}


}
