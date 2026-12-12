<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" %>	



					{title:"<s:message code="label.entity.id" text="Id"/>", name:"priceId", canFilter:false},
        			{title:"<s:message code="label.entity.name" text="Name"/>", name:"name", canFilter:false},
        			{title:"<s:message code="label.product.price" text="Price"/>", name:"price", canFiler:false},
        			{title:"<s:message code="label.product.price.special" text="Special price"/>", name:"specialPrice", canFiler:false},
        			{title:"<s:message code="label.entity.details" text="Details"/>", name: "buttonField", align: "center",canFilter:false,canSort:false, canReorder:false}
