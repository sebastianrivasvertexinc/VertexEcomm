<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" %>		

<jsp:include page="/common/adminRichText.jsp"/>



                 
                 <div class="control-group">
                        <label for="integrationKeys['address']" class="required"><strong><s:message code="module.payment.moneyorder.adress" text="Cheque must be made to this address"/></strong></label>
	                        <div class="controls">
	                        <span class="help-inline">
	                        	<c:if test="${address!=null}">
	                        		<span id="identifiererrors" class="error"><s:message code="module.payment.moneyorder.message.address" text="Field in error"/></span>
	                        	</c:if>
	                        </span>
	                        		<br/>
	                        		
                        <textarea rows="8" data-rich-text id="integrationKeys['address']" name="integrationKeys['address']">
                        				<c:out value="${configuration.integrationKeys['address']}"/>
                        			 </textarea>
	                        		
	                        		
	                        		
	                        </div>

                  </div>
