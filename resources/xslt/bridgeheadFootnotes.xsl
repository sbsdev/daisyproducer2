<?xml version="1.0" encoding="utf-8"?>

<xsl:stylesheet version="2.0"
                xmlns="http://www.daisy.org/z3986/2005/dtbook/"
                xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
                xmlns:dtb="http://www.daisy.org/z3986/2005/dtbook/"
                exclude-result-prefixes="dtb">

  <xsl:key name="bridgehead-refs" match="dtb:bridgehead//dtb:noteref"
           use="replace(@idref, '^#', '')"/>

  <!-- Pipeline 1 puts the footnote inside a LaTeX section title, which
       cannot contain a paragraph break. It emits a break after each p
       with a following sibling, even if that sibling is just whitespace. -->
  <xsl:template match="dtb:note[key('bridgehead-refs', @id)][dtb:p][not(* except dtb:p)]">
    <xsl:copy>
      <xsl:copy-of select="@*"/>
      <p>
        <xsl:apply-templates select="node() except text()[not(normalize-space())]" mode="inline"/>
      </p>
    </xsl:copy>
  </xsl:template>

  <xsl:template match="dtb:p" mode="inline">
    <xsl:if test="preceding-sibling::dtb:p"><br/></xsl:if>
    <xsl:choose>
      <xsl:when test="@*">
        <span><xsl:copy-of select="@*|node()"/></span>
      </xsl:when>
      <xsl:otherwise><xsl:copy-of select="node()"/></xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <xsl:template match="node()|@*" mode="#all">
    <xsl:copy>
      <xsl:apply-templates select="@*|node()"/>
    </xsl:copy>
  </xsl:template>

</xsl:stylesheet>
