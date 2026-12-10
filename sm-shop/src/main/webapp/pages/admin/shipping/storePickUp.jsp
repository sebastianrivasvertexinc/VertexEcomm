<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ page session="false" %>		

<jsp:include page="/common/adminRichText.jsp"/>
                 
                 <div class="control-group">
                        <label for="integrationKeys['note']" class="required"><strong><s:message code="module.shipping.storePickUp.address" text="Pick up address that will be displayed to the client"/></strong></label>
	                        <div class="controls">
			                        <span class="help-inline">
			                        	<c:if test="${address!=null}">
			                        		<span id="identifiererrors" class="error"><s:message code="module.shipping.storePickUp.address.message" text="Pick up address is a required field"/></span>
			                        	</c:if>
			                        </span>
	                        		<br/>
	                        		
                        <textarea rows="8" data-rich-text id="integrationKeys['note']" name="integrationKeys['note']">
                        				<c:out value="${configuration.integrationKeys['note']}"/>
                        			</textarea>
	                        		
	                        		
	                        		
	                        </div>

                  </div>
