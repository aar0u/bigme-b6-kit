"""Search book sites for covers and let the user pick one in the terminal."""

from base64 import b64encode
from concurrent.futures import ThreadPoolExecutor
from html import unescape
from http.client import HTTPException
from itertools import chain, zip_longest
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
from typing import NamedTuple
from urllib.parse import quote
from urllib.request import Request, urlopen


MAX_COVERS = 8
MAX_BYTES = 10 * 1024 * 1024
ROWS = 10
SLOT = 19  # terminal columns per cover: a 3:4 image 10 rows high, plus a gap
# Bing leaves the image data out of the page for a shorter User-Agent.
USER_AGENT = 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36'
PAGE_DATA = re.compile(r'<script id="vite-plugin-ssr_pageContext"[^>]*>(.*?)</script>', re.S)
SOURCE_ERRORS = (OSError, HTTPException, ValueError, KeyError, TypeError, AttributeError)


class Cover(NamedTuple):
    title: str
    author: str
    source: str
    url: str


def fetch(url):
    headers = {'User-Agent': USER_AGENT}
    # Douban's image host answers 418 without a Referer from its own site.
    if 'douban' in url:
        headers['Referer'] = 'https://book.douban.com/'
    # Image links may contain Chinese, which urlopen does not take.
    url = quote(url, safe="%/:?#[]@!$&'()*+,;=~")
    with urlopen(Request(url, headers=headers), timeout=6) as response:
        data = response.read(MAX_BYTES + 1)
    if len(data) > MAX_BYTES:
        raise ValueError(f'{url} is larger than {MAX_BYTES} bytes')
    return data


def search_qidian(query):
    page = fetch(f'https://m.qidian.com/soushu/{quote(query, safe="")}.html').decode()
    data = PAGE_DATA.search(page)
    if not data:
        raise ValueError('no book data in the page')
    records = json.loads(data[1])['pageContext']['pageProps']['pageData']['bookInfo']['records']
    return [Cover(book['bName'], book['bAuth'], 'Qidian', 'https:' + re.sub(r'/\d+$', '/600', book['imgUrl'])) for book in records]


def search_weread(query):
    data = json.loads(fetch(f'https://weread.qq.com/web/search/global?keyword={quote(query)}&maxIdx=0&fragmentSize=120&count=10'))
    books = [item['bookInfo'] for item in data['books']]
    return [Cover(book['title'], book['author'], 'WeRead', book['cover'].replace('/s_', '/t9_')) for book in books]


def search_douban(query):
    books = json.loads(fetch(f'https://book.douban.com/j/subject_suggest?q={quote(query)}'))
    return [Cover(book['title'], book['author_name'], 'Douban', book['pic'].replace('/s/public/', '/l/public/'))
            for book in books if book['type'] == 'b']


def search_bing(query):
    # Tall images of the e-book are mostly real covers; other searches return photos of used copies.
    page = fetch('https://www.bing.com/images/async?first=1&count=20&mmasync=1&qft=+filterui:aspect-tall'
                 f'&q={quote(query + " 電子書")}').decode()
    images = [json.loads(unescape(data)) for data in re.findall(r' m="(\{&quot;.*?\})"', page)]
    # Bing returns loosely related images for any query, so none means the page has changed.
    if not images:
        raise ValueError('no image data in the page')
    return [Cover(image['t'], '', 'Bing', image['murl']) for image in images if image['murl'].startswith('http')]


BOOK_SITES = {'Qidian': search_qidian, 'WeRead': search_weread, 'Douban': search_douban}


def media_type(image):
    if image.startswith(b'\xff\xd8\xff'):
        return 'image/jpeg'
    if image.startswith(b'\x89PNG\r\n\x1a\n'):
        return 'image/png'
    raise ValueError('not a JPEG or PNG image')


def convert(image, *options):
    try:
        # The whitelist stops a playlist disguised as an image from opening other files or URLs.
        return subprocess.run(
            ['ffmpeg', '-v', 'error', '-protocol_whitelist', 'pipe', '-i', 'pipe:0', '-frames:v', '1',
             *options, '-f', 'image2pipe', 'pipe:1'],
            input=image, capture_output=True, check=True, timeout=20).stdout
    except subprocess.CalledProcessError as exc:
        reason = exc.stderr.decode(errors='replace').strip().rpartition('\n')[2]
        raise ValueError(f'ffmpeg: {reason}') from None
    except subprocess.TimeoutExpired:
        raise ValueError('ffmpeg timed out') from None


def cover_image(image):
    """Return a JPEG or PNG as it is; convert formats such as WebP that EPUB readers may not support."""
    try:
        media_type(image)
        return image
    except ValueError:
        if not shutil.which('ffmpeg'):
            raise
    return convert(image, '-c:v', 'mjpeg', '-q:v', '2')


def book_name(title):
    """Reduce a file name such as 《书名》（精校版）作者：某某 to the book's name."""
    quoted = re.search(r'《(.+?)》', title)
    if quoted:
        return quoted[1].strip()
    name = re.sub(r'[(（\[【].*?[)）\]】]', ' ', title)
    name = re.sub(r'[\s_-]*作者.*', '', name)
    return name.strip(' _-') or title


def find_covers(title, author):
    """Return up to MAX_COVERS (cover, image bytes) pairs.

    Books with the closest titles come first; web images fill the remaining places.
    """
    def search(name, source, query=title):
        try:
            return source(query)
        except SOURCE_ERRORS as exc:
            print(f'{name} search failed: {type(exc).__name__}: {exc}')
            return []

    def download(cover):
        try:
            return cover, cover_image(fetch(cover.url))
        except SOURCE_ERRORS as exc:
            return cover, exc

    def key(text):
        return re.sub(r'\W', '', text).lower()

    wanted = key(title)
    found = []
    with ThreadPoolExecutor(MAX_COVERS) as pool:
        # An author in the query helps Bing, but makes the book sites miss the book.
        web = pool.submit(search, 'Bing', search_bing, f'{title} {author}'.strip())
        interleaved = chain.from_iterable(zip_longest(*pool.map(search, BOOK_SITES, BOOK_SITES.values())))
        books = [cover for cover in interleaved
                 if cover and wanted in key(cover.title) and key(author) in key(cover.author)]
        books.sort(key=lambda cover: len(key(cover.title)))
        images = sorted(web.result(), key=lambda cover: wanted not in key(cover.title))
        # Some web images are gone or refuse downloads, so try more than needed.
        candidates = (books[:MAX_COVERS] + images)[:2 * MAX_COVERS]
        for cover, image in pool.map(download, candidates):
            if len(found) == MAX_COVERS:
                break
            if isinstance(image, Exception):
                print(f'{cover.source} image skipped: {type(image).__name__}: {image}: {cover.url}')
            else:
                found.append((cover, image))
    return found


def thumbnail(image):
    """Convert to a 3:4 PNG, because the kitty graphics protocol does not take JPEG."""
    size = '300:400'
    return convert(
        image, '-vf',
        f'scale={size}:force_original_aspect_ratio=decrease,format=rgba,pad={size}:(ow-iw)/2:(oh-ih)/2:color=black@0',
        '-c:v', 'png')


def kitty_image(png):
    data = b64encode(png).decode()
    chunks = [data[i:i + 4096] for i in range(0, len(data), 4096)]
    out = []
    for i, chunk in enumerate(chunks):
        # C=1 leaves the cursor in place; q=2 keeps kitty's replies out of the prompt.
        control = f'a=T,f=100,r={ROWS},C=1,q=2,' if i == 0 else ''
        out.append(f'\x1b_G{control}m={int(i < len(chunks) - 1)};{chunk}\x1b\\')
    return ''.join(out)


def show_images(images):
    per_line = min(MAX_COVERS // 2, max(1, shutil.get_terminal_size().columns // SLOT))
    for start in range(0, len(images), per_line):
        line = images[start:start + per_line]
        print(''.join(f'[{start + i}]'.ljust(SLOT) for i in range(1, len(line) + 1)).rstrip())
        # Scroll first, so drawing near the bottom of the screen does not move the origin.
        print('\n' * ROWS + f'\x1b[{ROWS}A', end='')
        for i, image in enumerate(line):
            print(f'\x1b[{i * SLOT + 1}G' + (kitty_image(image) if image else '(no preview)'), end='')
        print(f'\x1b[{ROWS}B\r', end='', flush=True)


def show(found):
    def preview(item):
        cover, image = item
        try:
            return thumbnail(image)
        except (OSError, ValueError) as exc:
            print(f'No preview: {exc}: {cover.url}')
            return None

    if os.environ.get('TERM') == 'xterm-kitty' and shutil.which('ffmpeg'):
        with ThreadPoolExecutor() as pool:
            thumbnails = list(pool.map(preview, found))
        show_images(thumbnails)
    else:
        print('Previews need kitty and ffmpeg; open the links instead.')
    for i, (cover, _) in enumerate(found, 1):
        name = f'{cover.title} / {cover.author}' if cover.author else cover.title
        label = f'{name} ({cover.source}) {cover.url}'
        print(f'{i}. ' + ''.join(char for char in label if char.isprintable()))


def pick_cover(title, author):
    """Return the chosen image, or None when the user skips the cover."""
    name = book_name(title)
    print(f'Searching covers for "{name}"' + (f' by {author}' if author else '') + '...')
    found = find_covers(name, author)
    if found:
        show(found)
        prompt = f'Cover: 1-{len(found)} to choose, an image file or URL, or Enter to skip: '
    else:
        prompt = 'No covers found. Enter an image file or URL, or Enter to skip: '
    while True:
        try:
            answer = input(prompt).strip()
        except EOFError:
            print()
            return None
        if not answer:
            return None
        if answer.isdecimal() and 1 <= int(answer) <= len(found):
            return found[int(answer) - 1][1]
        try:
            if answer.startswith(('http://', 'https://')):
                return cover_image(fetch(answer))
            # Terminals quote the path of a file dropped on them.
            return cover_image(Path(answer.strip('\'"')).expanduser().read_bytes())
        except (OSError, HTTPException, ValueError) as exc:
            print(f'Cannot use that image: {exc}')
