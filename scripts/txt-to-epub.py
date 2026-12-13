#!/usr/bin/env python3
"""Convert a TXT novel to EPUB 3 without guessing headings from blank lines."""

import argparse
from datetime import datetime, timezone
from html import escape
from pathlib import Path
import re
from uuid import NAMESPACE_URL, uuid5
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile


NUMBER = r"[0-9０-９〇零一二三四五六七八九十百千万亿两]+"
NUMBERED = rf"第\s*{NUMBER}\s*"
CHAPTER = rf"{NUMBERED}[章节節回]"
VOLUME = rf"{NUMBERED}卷"
SEPARATOR = r"[\s:：.．、·•・—–-]"
TITLE_TAIL = rf"(?:{SEPARATOR}.*)?"
CHAPTER_PATTERN = (
    rf"(?:{VOLUME}\s+)?{CHAPTER}{TITLE_TAIL}"
    rf"|{VOLUME}(?!{SEPARATOR}+{CHAPTER}){TITLE_TAIL}"
    rf"|卷\s*{NUMBER}|序章|终章|終章|后记|後記|尾声|尾聲|番外{TITLE_TAIL}"
)
INVALID_XML = re.compile(r"[^\x09\x0A\x0D\x20-\uD7FF\uE000-\uFFFD\U00010000-\U0010FFFF]")
CONTAINER = '''<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="EPUB/package.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>'''
STYLESHEET = '''body { margin: 0; }
h1 { text-align: center; font-size: 1.25em; margin: 0.8em 0 1em; }
p { text-indent: 2em; margin: 0; white-space: pre-wrap; }
p.indented { text-indent: 0; }
'''


def split_chapters(text, pattern):
    chapters = []
    headings, paragraphs = [], []
    for line in text.split('\n'):
        if not line.strip():
            continue
        if pattern.fullmatch(line.strip()):
            if paragraphs:
                chapters.append((headings, paragraphs))
                headings, paragraphs = [], []
            headings.append(line)
        else:
            paragraphs.append(line)
    if headings or paragraphs:
        chapters.append((headings, paragraphs))
    return chapters


def xhtml(title, body):
    return f'''<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" xml:lang="zh-CN" lang="zh-CN">
<head><title>{escape(title)}</title><link rel="stylesheet" type="text/css" href="book.css"/></head>
<body>{body}</body></html>'''


def paragraph(line):
    marker = ' class="indented"' if line[0].isspace() else ''
    return f'<p{marker}>{escape(line)}</p>'


def write_epub(archive, chapters, title, author, modified, uid):
    publication_title = escape(title)
    creator = f'<dc:creator>{escape(author)}</dc:creator>' if author else ''
    manifest, spine, navigation = [], [], []
    archive.writestr('mimetype', 'application/epub+zip', compress_type=ZIP_STORED)
    archive.writestr('META-INF/container.xml', CONTAINER)
    archive.writestr('EPUB/book.css', STYLESHEET)
    for i, (headings, paragraphs) in enumerate(chapters, 1):
        chapter = f'chapter-{i:03d}'
        href = f'{chapter}.xhtml'
        label = headings[-1].strip() if headings else '正文'
        manifest.append(f'<item id="{chapter}" href="{href}" media-type="application/xhtml+xml"/>')
        spine.append(f'<itemref idref="{chapter}"/>')
        elements = []
        if not headings:
            navigation.append(f'<li><a href="{href}">{label}</a></li>')
        for j, heading in enumerate(headings, 1):
            anchor = f'heading-{j}'
            target = f'{href}#{anchor}' if len(headings) > 1 else href
            navigation.append(f'<li><a href="{target}">{escape(heading.strip())}</a></li>')
            elements.append(f'<h1 id="{anchor}">{escape(heading)}</h1>')
        elements.extend(map(paragraph, paragraphs))
        body = '\n'.join(elements)
        archive.writestr(f'EPUB/{href}', xhtml(label, f'<section epub:type="chapter">{body}</section>'))
    archive.writestr('EPUB/nav.xhtml', xhtml('目录', '<nav epub:type="toc" id="toc"><h1>目录</h1><ol>' + '\n'.join(navigation) + '</ol></nav>'))
    archive.writestr('EPUB/package.opf', f'''<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="book-id" xml:lang="zh-CN">
<metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
<dc:identifier id="book-id">{uid}</dc:identifier><dc:title>{publication_title}</dc:title><dc:language>zh-CN</dc:language>{creator}
<meta property="dcterms:modified">{modified}</meta>
</metadata><manifest>
<item id="nav" href="nav.xhtml" properties="nav" media-type="application/xhtml+xml"/>
<item id="css" href="book.css" media-type="text/css"/>
{chr(10).join(manifest)}
</manifest><spine>{chr(10).join(spine)}</spine></package>''')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path, help='Source TXT file')
    parser.add_argument('output', type=Path, nargs='?', help='Output EPUB; defaults to the source path with .epub')
    parser.add_argument('--title', help='EPUB title; defaults to the TXT file name without its extension')
    parser.add_argument('--author', help='Optional EPUB author')
    parser.add_argument('--encoding', default='utf-8-sig', help='TXT encoding; default: utf-8-sig')
    parser.add_argument('--chapter-pattern', default=CHAPTER_PATTERN, help='Regex matched against a whole stripped line')
    args = parser.parse_args()
    source = args.source
    output = args.output or source.with_suffix('.epub')
    if output.suffix.lower() != '.epub':
        parser.error('Output path must end in .epub.')
    title = args.title or source.stem
    try:
        text = source.read_text(encoding=args.encoding)
        pattern = re.compile(args.chapter_pattern)
        for value in (text, title, args.author or ''):
            invalid = INVALID_XML.search(value)
            if invalid:
                parser.error(f'Input contains an invalid XML character: U+{ord(invalid[0]):04X}.')
        chapters = split_chapters(text, pattern)
        if not chapters:
            parser.error('The input has no readable text.')
        modified = datetime.fromtimestamp(source.stat().st_mtime, timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')
        uid = uuid5(NAMESPACE_URL, title + '\n' + text).urn
        with output.open('xb') as file:
            try:
                with ZipFile(file, 'w', compression=ZIP_DEFLATED) as archive:
                    write_epub(archive, chapters, title, args.author, modified, uid)
            except BaseException:
                file.close()
                output.unlink()
                raise
    except (OSError, UnicodeError, LookupError, re.error) as exc:
        parser.exit(1, f'{exc}\n')
    headings = sum(len(titles) for titles, _ in chapters)
    paragraphs = sum(len(lines) for _, lines in chapters)
    print(f'{output}: {headings} chapter headings, {paragraphs} body paragraphs')
    if headings == 0:
        print('No chapter headings matched. The EPUB has one text section; use --chapter-pattern to split it.')


if __name__ == '__main__':
    main()
