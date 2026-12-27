<#import "template.ftl" as layout>
<#import "buttons.ftl" as buttons>
<#assign webBaseUrl = (realm.attributes['unifyWebBaseUrl'])!''>
<@layout.registrationLayout displayMessage=false; section>
    <#if section = "header">
        <#if messageHeader??>
            ${kcSanitize(msg("${messageHeader}"))?no_esc}
        <#else>
            ${message.summary}
        </#if>
    <#elseif section = "form">
    <div id="kc-info-message">
        <p class="instruction">${message.summary}<#if requiredActions??><#list requiredActions>: <b><#items as reqActionItem>${kcSanitize(msg("requiredAction.${reqActionItem}"))?no_esc}<#sep>, </#items></b></#list><#else></#if></p>
        <#if pageRedirectUri?has_content>
            <p><a href="${pageRedirectUri}">${msg("backToApplication")}</a></p>
        <#elseif actionUri?has_content>
            <p><a href="${actionUri}">${msg("proceedWithAction")}</a></p>
        <#elseif !(skipLink??) && (client.baseUrl)?has_content>
            <p><a href="${client.baseUrl}">${msg("backToApplication")}</a></p>
        <#else>
            <#assign target = webBaseUrl?has_content?then(webBaseUrl, url.loginUrl)>
            <@buttons.actionGroup>
                <@buttons.buttonLink href=target label="backToLogin" id="kc-back-to-login"/>
            </@buttons.actionGroup>
        </#if>
    </div>
    </#if>
</@layout.registrationLayout>
