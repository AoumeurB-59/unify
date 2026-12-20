<#macro emailLayout>
<#assign direction = (ltr?then('ltr','rtl'))>
<html lang="${locale.language}" dir="${direction}">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>${msg("unifyBrandName")}</title>
</head>
<body style="margin:0;padding:0;background:#eef4fb;font-family:Arial,Helvetica,sans-serif;color:#1c2b3a;">
  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background:#eef4fb;padding:24px 0;">
    <tr>
      <td align="center">
        <table role="presentation" width="600" cellspacing="0" cellpadding="0" style="background:#ffffff;border-radius:12px;border-top:4px solid #1f5f99;max-width:600px;width:100%;">
          <tr>
            <td style="padding:24px 28px 8px 28px;text-align:${ltr?then('left','right')};">
              <div style="font-size:22px;font-weight:bold;color:#1f5f99;">${msg("unifyBrandName")}</div>
              <div style="font-size:13px;color:#4a6278;">${msg("unifyTagline")}</div>
            </td>
          </tr>
          <tr>
            <td style="padding:16px 28px 24px 28px;font-size:15px;line-height:1.6;text-align:${ltr?then('left','right')};">
              <#nested>
            </td>
          </tr>
          <tr>
            <td style="padding:16px 28px;border-top:1px solid #dce9f7;font-size:12px;color:#4a6278;text-align:${ltr?then('left','right')};">
              ${msg("unifyEmailFooter")}
            </td>
          </tr>
        </table>
      </td>
    </tr>
  </table>
</body>
</html>
</#macro>
