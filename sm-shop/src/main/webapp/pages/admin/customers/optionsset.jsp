<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ taglib uri="jakarta.tags.core" prefix="c"%>
<%@ taglib uri="jakarta.tags.functions" prefix="fn"%>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s"%>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form"%>

<%@ page session="false"%>

<script src="<c:url value="/resources/js/jquery.alphanumeric.pack.js" />"></script>


<script type="text/javascript">

$(document).ready(function() {

	$('#sortOrder').numeric();

});
	
</script>



<div class="tabbable">

	<jsp:include page="/common/adminTabs.jsp" />

	<div class="tab-content">

		<div class="tab-pane active" id="customer-section">



			<div class="sm-ui-component">


				<h3>
					<s:message code="menu.customer-options-set"
						text="Manage customer options set" />
				</h3>

				<c:url var="createOptionSet"
					value="/admin/customers/optionsset/save.html" />
				<form:form method="POST" modelAttribute="optionSet"
					action="${createOptionSet}" cssClass="form-inline">


					<div class="control-group">
						<label>
							<s:message code="label.customer.option" text="Option" />
						</label>
						<div class="controls">
							<form:select path="customerOption.id">
								<form:options items="${options}" itemValue="id"
									itemLabel="descriptionsSettoList[0].name" />
							</form:select>
						</div>
					</div>


					<div class="control-group">
						<label>
							<s:message code="label.customer.option.value" text="Option value" />
						</label>
						<div class="controls">
							<form:select path="customerOptionValue.id">
								<form:options items="${optionsValues}" itemValue="id"
									itemLabel="descriptionsSettoList[0].name" />
							</form:select>
							<span class="help-inline"> <c:if
									test="${errorMessageAssociation!=null}">
									<span id="identifiererrors" class="error"><c:out
											value="${errorMessageAssociation}" />
									</span>
								</c:if> </span>
						</div>
					</div>


					<div class="control-group">
						<label class="required">
							<s:message code="label.entity.order" text="Order" />
						</label>
						<div class="controls">
							<form:input id="sortOrder" path="sortOrder" />
							<span class="help-inline"><form:errors path="sortOrder"
									cssClass="error" />
							</span>

						</div>
					</div>


					<button type="submit" class="btn btn-success">
						<s:message code="label.generic.add" text="Add" />
					</button>

				</form:form>



				<s:message code="menu.customer-options-list" text="Customer option sets" var="listTitle" />
				<admin:catalogueList title="${listTitle}" entity="id"
				                     endpoint="/admin/customers/optionsset/paging.html"
				                     groupBy="optionCode"
				                     remove="/admin/customers/optionsset/remove.html"
				                     update="/admin/customers/optionsset/update.html"
				                     columns="id:label.entity.id,optionCode:label.customer.option.code,optionName:label.customer.option.name,optionValueCode:label.customer.optionvalue.code,optionValueName:label.customer.optionvalue.name,order:label.entity.order:integer" />




			</div>











		</div>


	</div>

</div>
