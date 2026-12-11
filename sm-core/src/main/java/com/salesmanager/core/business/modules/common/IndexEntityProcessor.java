package com.salesmanager.core.business.modules.common;

import java.io.IOException;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.salesmanager.core.business.services.search.ElasticsearchClient;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.generic.SalesManagerEntity;


public class IndexEntityProcessor {
	
	private static final String INDEX_NAME = "events_";
	private static final ObjectMapper MAPPER = new ObjectMapper()
			.disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);

	@Autowired
	private ElasticsearchClient elasticsearchClient;

	protected void index(String storeCode, String id, Mapping mapping) throws IOException {
		elasticsearchClient.index(INDEX_NAME + storeCode.toLowerCase(Locale.ROOT), id, MAPPER.writeValueAsString(mapping));
	}
	protected class Mapping {
		@SuppressWarnings("rawtypes")
		private SalesManagerEntity entity;
		private Customer customer;
		private String event;
		private String entityType;
		@SuppressWarnings("rawtypes")
		public Mapping(String entityType, String event, SalesManagerEntity entity, Customer customer) {
			this.entity = entity;
			this.customer = customer;
			this.event = event;
			this.entityType = entityType;
		}
		@SuppressWarnings("rawtypes")
		public SalesManagerEntity getEntity() {
			return entity;
		}
		public Customer getCustomer() {
			return customer;
		}
		public String getEvent() {
			return event;
		}
		public String getEntityType() {
			return entityType;
		}
	}

}
