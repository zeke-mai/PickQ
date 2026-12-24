package com.pickq;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recognize only image tags. All other workbook text stays literal, including inequalities. */
final class ImageTags {
  private static final Pattern TAG = Pattern.compile(
      "(?i)\\\\?(?:<img(?=[\\s/>])([^<>]{0,8192})>(?:</img\\s*>)?"
          + "|&lt;img(?=\\s|/|&gt;)([^<>]{0,8192}?)&gt;(?:&lt;/img\\s*&gt;)?)");
  private static final Pattern ATTRIBUTE = Pattern.compile(
      "(?:^|\\s)([a-zA-Z_][\\w:.-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"']+))");

  static final class Tag {
    final int start, end;
    final String url, alt;

    Tag(Matcher tag) {
      start = tag.start();
      end = tag.end();
      String attributes = tag.group(1) != null ? tag.group(1) : tag.group(2);
      attributes = attributes.trim().replace("\\\"", "\"").replace("\\'", "'")
          .replace("&quot;", "\"").replace("&#34;", "\"").replace("&apos;", "'").replace("&#39;", "'");
      if (attributes.endsWith("/")) attributes = attributes.substring(0, attributes.length() - 1);
      String href = "", src = "", description = "";
      Matcher attribute = ATTRIBUTE.matcher(attributes);
      while (attribute.find()) {
        String name = attribute.group(1);
        String value = attribute.group(2);
        if (value == null) value = attribute.group(3);
        if (value == null) value = attribute.group(4);
        value = value.trim().replace("&#38;", "&").replace("&#x26;", "&").replace("&amp;", "&");
        if (name.equalsIgnoreCase("href")) href = value;
        if (name.equalsIgnoreCase("src")) src = value;
        if (name.equalsIgnoreCase("alt")) description = value;
      }
      String source = href.isEmpty() ? src : href;
      url = source.startsWith("//") ? "https:" + source : source;
      alt = description.isEmpty() ? "图片" : description;
    }
  }

  static List<Tag> find(CharSequence text) {
    Matcher matcher = TAG.matcher(text);
    if (!matcher.find()) return Collections.emptyList();
    List<Tag> tags = new ArrayList<>();
    do {
      tags.add(new Tag(matcher));
    } while (matcher.find());
    return tags;
  }

  // Compact lists never start a network request or expose long, possibly signed URLs.
  static String summary(String text) {
    List<Tag> tags = find(text);
    if (tags.isEmpty()) return text;
    StringBuilder result = new StringBuilder();
    int offset = 0;
    for (Tag tag : tags) {
      result.append(text, offset, tag.start).append('[').append(tag.alt).append(']');
      offset = tag.end;
    }
    return result.append(text, offset, text.length()).toString();
  }

  private ImageTags() {}
}
