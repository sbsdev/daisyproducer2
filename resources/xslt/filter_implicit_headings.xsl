<?xml version="1.0" encoding="utf-8"?>

<xsl:stylesheet version="2.0"
                xmlns="http://www.daisy.org/z3986/2005/dtbook/"
                xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
                xmlns:dtb="http://www.daisy.org/z3986/2005/dtbook/"
                exclude-result-prefixes="dtb">

  <xsl:output method="xml" encoding="utf-8" indent="no"
              doctype-public="-//NISO//DTD dtbook 2005-3//EN"
              doctype-system="http://www.daisy.org/z3986/2005/dtbook-2005-3.dtd" />

  <xsl:param name="trim-headings" select="false()"/>

  <!-- Drop implicit headings-->
  <xsl:template match="//(dtb:frontmatter|dtb:rearmatter)//(dtb:h1|dtb:h2|dtb:h3|dtb:h4|dtb:h5|dtb:h6)[tokenize(@class,'\s+')='implicit']"/>

  <!-- In large print, trim the heading as a whole, preserving spaces
       between inline elements and within the title. -->
  <xsl:variable name="heading-names" select="('h2', 'h3', 'h4', 'h5', 'h6')"/>
  <xsl:template match="dtb:*[$trim-headings][local-name() = $heading-names]//text()">
    <xsl:variable name="heading" select="ancestor::dtb:*[local-name() = $heading-names][1]"/>
    <xsl:variable name="content" select="$heading//text()[normalize-space()]"/>
    <xsl:if test="$content and not(. &lt;&lt; $content[1] or . &gt;&gt; $content[last()])">
      <xsl:variable name="text" select="if (. is $content[1]) then replace(., '^\s+', '') else ."/>
      <xsl:value-of select="if (. is $content[last()]) then replace($text, '\s+$', '') else $text"/>
    </xsl:if>
  </xsl:template>

  <!-- Copy all other nodes and attributes -->
  <xsl:template match="node()|@*">
    <xsl:copy>
      <xsl:apply-templates select="@*|node()"/>
    </xsl:copy>
  </xsl:template>

</xsl:stylesheet>
