<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" %>				
				






<jsp:include page="/common/adminTabs.jsp" />
<div class="tabbable">
  					
  					 	<div class="tab-content">

    						<div class="tab-pane active" id="taxrates-section">

								<div class="sm-ui-component">	
								<h3><s:message code="label.tax.taxclass.title" text="Tax classes" /></h3>	
								<br/>

								<c:url var="saveTaxClass" value="/admin/tax/taxclass/save.html"/>

								<form:form method="POST" modelAttribute="taxClass" action="${saveTaxClass}">	
				      				<form:errors path="*" cssClass="alert alert-error" element="div" />
									<div id="store.success" class="alert alert-success" style="<c:choose><c:when test="${success!=null}">display:block;</c:when><c:otherwise>display:none;</c:otherwise></c:choose>"><s:message code="message.success" text="Request successfull"/></div>    
												
				      			  	
				                 
				                    <div class="control-group">
				                        <label class="required"><s:message code="label.tax.taxclass" text="Tax class"/></label>
					                        <div class="controls">
					                        		<form:input cssClass="input-large" path="code" />
					                        </div>
				                    </div>
				                    
				                    <div class="control-group">
				                        <label class="required"><s:message code="label.tax.taxclass.name" text="Tax class name"/></label>
					                        <div class="controls">
					                        		<form:input cssClass="input-large" path="title" />
					                        </div>
				                    </div>
				                  
				                  
				                  	<form:hidden path="id" />
				                  	<form:hidden path="merchantStore.id" value="${requestScope.store.id}" />
							
							        <div class="form-actions">
				                  		<div class="pull-right">
				                  			<button type="submit" class="btn btn-success"><s:message code="button.label.submit" text="Submit"/></button>
				                  		</div>
				            	    </div>
				 
				            	 </form:form>
				            	 
				            	 
				            	 <br/><br/>

                <s:message code="label.tax.taxclass.title" text="Tax classes" var="listTitle" />
                <admin:catalogueList title="${listTitle}" entity="taxClassId"
                                     endpoint="/admin/tax/taxclass/paging.html"
                                     edit="/admin/tax/taxclass/edit.html"
                                     remove="/admin/tax/taxclass/remove.html"
                                     afterRemove="/admin/tax/taxclass/list.html"
                                     columns="taxClassId:label.entity.id,code:label.entity.code,name:label.entity.name" />
            </div>
        </div>
    </div>
</div>
