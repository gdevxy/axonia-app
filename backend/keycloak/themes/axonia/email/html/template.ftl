<#macro emailLayout>
<html>
<body style="font-family: Arial, Helvetica, sans-serif; color: #1f1230; background: #f6f2f7; margin: 0; padding: 0;">
  <div style="max-width: 520px; margin: 0 auto; padding: 24px;">
    <div style="font-family: 'Space Grotesk', Arial, sans-serif; font-size: 22px; font-weight: 700; color: #1f1230; letter-spacing: -0.02em; padding-bottom: 16px;">
      axonia
    </div>
    <div style="background: #ffffff; border: 1px solid #ddd3e3; border-radius: 16px; padding: 28px; font-size: 16px; line-height: 1.55;">
      <#nested>
    </div>
    <div style="color: #635673; font-size: 13px; padding-top: 16px;">
      axonia, Communities of Practice for Software Engineering.
    </div>
  </div>
</body>
</html>
</#macro>
