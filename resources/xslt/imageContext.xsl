<?xml version="1.0" encoding="utf-8"?>

<!-- For every img with alt="Illustration" emit the context that is
     sent to the LLM: book title, heading of the enclosing level,
     caption and the surrounding paragraphs (up to 5 before the image,
     topped up to 3 with paragraphs after it, all from the innermost
     enclosing level). The 4000 character cap is applied by the caller.

     Run this after filterBrlContractionhints.xsl so the braille markup
     is gone. -->

<xsl:stylesheet version="3.0"
                xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
                xmlns:xs="http://www.w3.org/2001/XMLSchema"
                xmlns:dtb="http://www.daisy.org/z3986/2005/dtbook/"
                xmlns:f="local-functions"
                exclude-result-prefixes="#all">

  <xsl:output method="xml" indent="yes"/>

  <!-- paragraphs inside these are not part of the running text -->
  <xsl:variable name="excluded" select="('prodnote', 'caption', 'note', 'annotation', 'imggroup')"/>

  <!-- text of an element without page numbers and note references -->
  <xsl:function name="f:text" as="xs:string">
    <xsl:param name="el" as="element()"/>
    <xsl:sequence select="normalize-space(string-join(
                            $el//text()[not(ancestor::dtb:pagenum or ancestor::dtb:noteref)], ''))"/>
  </xsl:function>

  <xsl:template match="/">
    <images>
      <xsl:apply-templates select="//dtb:img[normalize-space(@alt) = 'Illustration']"/>
    </images>
  </xsl:template>

  <xsl:template match="dtb:img">
    <xsl:variable name="img" select="."/>
    <xsl:variable name="title"
                  select="normalize-space((root()//dtb:meta[@name = 'dc:Title']/@content, root()//dtb:doctitle)[1])"/>
    <xsl:variable name="level" select="ancestor::*[matches(local-name(), '^level[1-6]?$')][1]"/>
    <xsl:variable name="paras"
                  select="$level//dtb:p[not(ancestor::*[local-name() = $excluded])]
                                       [not(descendant::dtb:img intersect $img)]
                                       [f:text(.) != '']"/>
    <xsl:variable name="before" select="$paras[. &lt;&lt; $img][position() > last() - 5]"/>
    <xsl:variable name="after"
                  select="if (count($before) &lt; 3)
                          then $paras[. >> $img][position() &lt;= 3 - count($before)]
                          else ()"/>
    <xsl:variable name="heading"
                  select="$level/(dtb:h1 | dtb:h2 | dtb:h3 | dtb:h4 | dtb:h5 | dtb:h6 | dtb:hd)[1]"/>
    <image src="{@src}" title="{$title}"
           heading="{if ($heading) then f:text($heading) else ''}"
           caption="{string-join(parent::dtb:imggroup/dtb:caption/f:text(.), ' ')}">
      <before>
        <xsl:for-each select="$before"><p><xsl:value-of select="f:text(.)"/></p></xsl:for-each>
      </before>
      <after>
        <xsl:for-each select="$after"><p><xsl:value-of select="f:text(.)"/></p></xsl:for-each>
      </after>
    </image>
  </xsl:template>

</xsl:stylesheet>
