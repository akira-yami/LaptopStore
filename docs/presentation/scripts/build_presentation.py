# -*- coding: utf-8 -*-
"""
Build LaptopStore 10-slide widescreen presentation (16:9).
Grounded in docs/knowledge/ and verified codebase facts.
"""

from pathlib import Path
from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.dml import MSO_LINE_DASH_STYLE
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.util import Inches, Pt

ROOT = Path(__file__).resolve().parents[3]
ASSETS = ROOT / "docs" / "presentation" / "assets"
OUT_PPTX = ROOT / "docs" / "presentation" / "LaptopStore_Presentation.pptx"

FONT = "Segoe UI"
SLIDE_W = Inches(13.333)
SLIDE_H = Inches(7.5)

# Brand & semantic palette (grounded in frontend/tailwind.config.js)
C_DARK_BG = RGBColor(0x14, 0x16, 0x1B)
C_DARK_CARD = RGBColor(0x1E, 0x22, 0x2B)
C_DARK_BORDER = RGBColor(0x2E, 0x34, 0x42)
C_LIGHT_BG = RGBColor(0xF8, 0xF9, 0xFB)
C_WHITE = RGBColor(0xFF, 0xFF, 0xFF)
C_BORDER = RGBColor(0xE2, 0xE5, 0xEC)

C_PRIMARY = RGBColor(0xC7, 0x46, 0x15)
C_ACCENT = RGBColor(0xF4, 0x76, 0x37)
C_PRIMARY_SOFT = RGBColor(0xFF, 0xF2, 0xE9)

C_INK = RGBColor(0x20, 0x21, 0x26)
C_MUTED = RGBColor(0x5C, 0x60, 0x6A)
C_LIGHT_TEXT = RGBColor(0xEA, 0xED, 0xF3)
C_DARK_MUTED = RGBColor(0xA3, 0xAB, 0xBA)

C_BLUE = RGBColor(0x2E, 0x61, 0xAD)
C_BLUE_SOFT = RGBColor(0xED, 0xF3, 0xFC)
C_GREEN = RGBColor(0x15, 0x74, 0x50)
C_GREEN_SOFT = RGBColor(0xE9, 0xF6, 0xEF)
C_RED = RGBColor(0xB6, 0x38, 0x38)
C_RED_SOFT = RGBColor(0xFF, 0xF0, 0xF0)
C_AMBER = RGBColor(0xB4, 0x53, 0x09)
C_AMBER_SOFT = RGBColor(0xFE, 0xF3, 0xC7)


def sample_corner_rgb(img_path: Path) -> RGBColor:
    with Image.open(img_path) as im:
        rgb = im.convert("RGB").getpixel((8, 8))
    return RGBColor(rgb[0], rgb[1], rgb[2])


def set_bg(slide, color: RGBColor):
    fill = slide.background.fill
    fill.solid()
    fill.fore_color.rgb = color


def set_notes(slide, text: str):
    notes = slide.notes_slide
    notes.notes_text_frame.text = text.strip()


def add_rect(slide, left, top, w, h, fill=None, border=None, border_pt=1.0, radius=None):
    shape_type = MSO_SHAPE.ROUNDED_RECTANGLE if radius is not None else MSO_SHAPE.RECTANGLE
    shp = slide.shapes.add_shape(shape_type, Inches(left), Inches(top), Inches(w), Inches(h))
    if radius is not None:
        shp.adjustments[0] = radius
    if fill is not None:
        shp.fill.solid()
        shp.fill.fore_color.rgb = fill
    else:
        shp.fill.background()
    if border is not None:
        shp.line.color.rgb = border
        shp.line.width = Pt(border_pt)
    else:
        shp.line.fill.background()
    return shp


def add_textbox(slide, left, top, w, h, word_wrap=True, anchor=MSO_ANCHOR.TOP):
    tb = slide.shapes.add_textbox(Inches(left), Inches(top), Inches(w), Inches(h))
    tf = tb.text_frame
    tf.word_wrap = word_wrap
    tf.vertical_anchor = anchor
    tf.margin_left = Inches(0.02)
    tf.margin_right = Inches(0.02)
    tf.margin_top = Inches(0.02)
    tf.margin_bottom = Inches(0.02)
    return tf


def add_para(tf, runs, size=10.5, color=C_INK, bold=False, align=PP_ALIGN.LEFT,
             space_after=4, line_spacing=1.18, first=False):
    p = tf.paragraphs[0] if first else tf.add_paragraph()
    p.alignment = align
    p.space_after = Pt(space_after)
    p.line_spacing = line_spacing
    if isinstance(runs, str):
        runs = [(runs, bold, color)]
    for item in runs:
        txt = item[0]
        r_bold = item[1] if len(item) > 1 else bold
        r_color = item[2] if len(item) > 2 else color
        r_size = item[3] if len(item) > 3 else size
        run = p.add_run()
        run.text = txt
        run.font.name = FONT
        run.font.size = Pt(r_size)
        run.font.bold = r_bold
        run.font.color.rgb = r_color
    return p


def add_pill(slide, left, top, w, h, text, fill, text_color, size=9.0, bold=True, border=None):
    shp = add_rect(slide, left, top, w, h, fill=fill, border=border, border_pt=0.9, radius=0.5)
    tf = shp.text_frame
    tf.word_wrap = False
    tf.vertical_anchor = MSO_ANCHOR.MIDDLE
    tf.margin_left = Inches(0.06)
    tf.margin_right = Inches(0.06)
    tf.margin_top = Inches(0.01)
    tf.margin_bottom = Inches(0.01)
    add_para(tf, text, size=size, color=text_color, bold=bold, align=PP_ALIGN.CENTER, space_after=0, first=True)
    return shp


def add_image_fit(slide, img_path: Path, left, top, max_w, max_h):
    with Image.open(img_path) as im:
        iw, ih = im.size
    ratio = iw / ih
    box_ratio = max_w / max_h
    if ratio >= box_ratio:
        w = max_w
        h = w / ratio
    else:
        h = max_h
        w = h * ratio
    x = left + (max_w - w) / 2
    y = top + (max_h - h) / 2
    slide.shapes.add_picture(str(img_path), Inches(x), Inches(y), Inches(w), Inches(h))


def add_header_footer(slide, slide_num: int, eyebrow: str, title: str, total: int = 10):
    set_bg(slide, C_LIGHT_BG)
    # Top terracotta accent stripe
    add_rect(slide, 0, 0, 13.333, 0.055, fill=C_PRIMARY)

    # Eyebrow
    tf_ey = add_textbox(slide, 0.55, 0.24, 10.5, 0.28)
    add_para(tf_ey, eyebrow.upper(), size=9.5, color=C_PRIMARY, bold=True, space_after=0, first=True)

    # Slide number pill top-right
    add_pill(slide, 11.95, 0.24, 0.83, 0.28, f"{slide_num:02d} / {total:02d}",
             fill=C_PRIMARY_SOFT, text_color=C_PRIMARY, size=9.0, bold=True)

    # Main Title
    tf_t = add_textbox(slide, 0.55, 0.50, 12.23, 0.48)
    add_para(tf_t, title, size=21.5, color=C_INK, bold=True, space_after=0, line_spacing=1.08, first=True)

    # Subtle divider
    add_rect(slide, 0.55, 1.03, 12.23, 0.015, fill=C_BORDER)

    # Footer
    add_rect(slide, 0.55, 7.08, 12.23, 0.012, fill=C_BORDER)
    tf_f = add_textbox(slide, 0.55, 7.12, 8.0, 0.26)
    add_para(tf_f, "LaptopStore · Đồ án Năm 3 · Báo cáo Tổng kết & Demo Sản phẩm",
             size=8.5, color=C_MUTED, space_after=0, first=True)
    tf_fr = add_textbox(slide, 9.5, 7.12, 3.28, 0.26)
    add_para(tf_fr, "https://web-production-9909b59f.up.railway.app/",
             size=8.5, color=C_BLUE, align=PP_ALIGN.RIGHT, space_after=0, first=True)


def add_accent_card(slide, left, top, w, h, title, body_lines, accent=C_PRIMARY,
                    fill=C_WHITE, title_size=11.5, body_size=9.5, space_after=3):
    add_rect(slide, left, top, w, h, fill=fill, border=C_BORDER, border_pt=0.9, radius=0.03)
    add_rect(slide, left, top + 0.08, 0.055, h - 0.16, fill=accent)
    tf = add_textbox(slide, left + 0.16, top + 0.09, w - 0.26, h - 0.16)
    add_para(tf, title, size=title_size, color=C_INK, bold=True, space_after=4, line_spacing=1.1, first=True)
    for line in body_lines:
        add_para(tf, line, size=body_size, color=C_MUTED, space_after=space_after, line_spacing=1.16)


# ==============================================================================
# SLIDE 01: COVER (DARK)
# ==============================================================================
def build_slide_01(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    hero_path = ASSETS / "diagram_01_hero.png"
    hero_bg = sample_corner_rgb(hero_path)
    set_bg(slide, C_DARK_BG)

    # Right hero visual with feathered edges on #14161B
    add_image_fit(slide, hero_path, 6.55, 0.50, 6.45, 5.75)
    add_rect(slide, 0, 0, 13.333, 0.06, fill=C_ACCENT)

    # Eyebrow pill
    add_pill(slide, 0.65, 0.68, 3.25, 0.34, "ĐỒ ÁN NĂM 3 · BÁO CÁO TỔNG KẾT",
             fill=RGBColor(0x2B, 0x1D, 0x18), text_color=C_ACCENT, size=9.5, bold=True,
             border=C_PRIMARY)

    # Title + Slogan
    tf_title = add_textbox(slide, 0.65, 1.22, 6.4, 1.65)
    add_para(tf_title, "LaptopStore", size=46, color=C_WHITE, bold=True, space_after=4, line_spacing=1.0, first=True)
    add_para(tf_title, "“Mở máy, mở điều mới”", size=20, color=C_ACCENT, bold=True, space_after=0, line_spacing=1.1)

    # Subtitle
    tf_sub = add_textbox(slide, 0.65, 2.75, 6.3, 0.95)
    add_para(tf_sub, [
        ("Website thương mại điện tử bán laptop tích hợp ", False, C_LIGHT_TEXT, 13.0),
        ("Trợ lý Spring AI tư vấn theo dữ liệu thật", True, C_WHITE, 13.0),
        (" & ", False, C_LIGHT_TEXT, 13.0),
        ("Hạ tầng Cloudflare Edge", True, C_WHITE, 13.0),
        (".", False, C_LIGHT_TEXT, 13.0),
    ], space_after=0, line_spacing=1.28, first=True)

    # Live URL pill
    add_pill(slide, 0.65, 3.82, 5.75, 0.40,
             "LIVE PRODUCTION:  https://web-production-9909b59f.up.railway.app/",
             fill=RGBColor(0x13, 0x2B, 0x22), text_color=RGBColor(0x5E, 0xEA, 0xB4),
             size=10.0, bold=True, border=C_GREEN)

    # Team & Advisor block
    add_rect(slide, 0.65, 4.48, 6.15, 0.95, fill=C_DARK_CARD, border=C_DARK_BORDER, radius=0.04)
    tf_team = add_textbox(slide, 0.85, 4.58, 5.8, 0.78)
    add_para(tf_team, [
        ("Giảng viên hướng dẫn:  ", False, C_DARK_MUTED, 10.5),
        ("ThS. Nguyễn Thanh Phước", True, C_WHITE, 11.0),
    ], space_after=6, first=True)
    add_para(tf_team, [
        ("Nhóm thực hiện:  ", False, C_DARK_MUTED, 10.5),
        ("Huy  ·  Kiệt  ·  Khang  ·  Đông", True, C_ACCENT, 11.0),
    ], space_after=0)

    # Bottom 6 tech badges across full width
    badges = [
        ("Spring Boot 4.1.1", "Java 21 / JVM 25", C_PRIMARY),
        ("Spring AI 2.0.2", "DeepSeek + Gemini", C_BLUE),
        ("PostgreSQL 17", "pgvector · 28 Flyway", C_GREEN),
        ("Cloudflare R2", "Edge Worker CDN", C_ACCENT),
        ("React 18 · TS", "Vite 6 · Tailwind", C_BLUE),
        ("VNPay · OAuth2", "HMAC-SHA512 · Railway", C_PRIMARY),
    ]
    bx = 0.65
    bw = 1.92
    gap = 0.12
    for top_txt, bot_txt, col in badges:
        add_rect(slide, bx, 6.08, bw, 0.82, fill=C_DARK_CARD, border=C_DARK_BORDER, radius=0.05)
        add_rect(slide, bx, 6.08, bw, 0.05, fill=col)
        tf_b = add_textbox(slide, bx + 0.1, 6.19, bw - 0.2, 0.62)
        add_para(tf_b, top_txt, size=10.0, color=C_WHITE, bold=True, align=PP_ALIGN.CENTER, space_after=2, first=True)
        add_para(tf_b, bot_txt, size=8.5, color=C_DARK_MUTED, align=PP_ALIGN.CENTER, space_after=0)
        bx += bw + gap

    set_notes(slide, """
[Slide 01 · ~30 giây · Người nói: Huy]
Em chào thầy và các bạn. Nhóm em gồm Huy, Kiệt, Khang và Đông, dưới sự hướng dẫn của ThS. Nguyễn Thanh Phước, xin trình bày đồ án LaptopStore: website bán laptop tích hợp trợ lý AI tư vấn chọn máy, với khẩu hiệu "Mở máy, mở điều mới".
Hệ thống dùng Spring Boot 4.1, Spring AI (DeepSeek + Gemini), PostgreSQL pgvector, React TypeScript, VNPay và Cloudflare R2 — toàn bộ đang chạy thật trên Railway để nhóm demo trực tiếp ngay sau phần trình bày ngắn gọn này.
""")


# ==============================================================================
# SLIDE 02: MARKET CONTEXT & 5 HIGHLIGHTS
# ==============================================================================
def build_slide_02(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_footer(slide, 2, "01 · BỐI CẢNH & GIÁ TRỊ CỐT LÕI",
                      "Giải đúng nỗi đau mua laptop — 5 điểm nổi bật chứng minh bằng Demo")

    # Top Strip: Market & Pain Points (2 side-by-side cards)
    add_accent_card(
        slide, 0.55, 1.22, 5.95, 1.15,
        "Bối cảnh thị trường TMĐT Việt Nam",
        [
            [("32 tỷ USD ", True, C_PRIMARY, 10.5),
             ("quy mô TMĐT 2025 (~12% tổng bán lẻ, tăng >20% YoY, dự kiến ", False, C_INK, 9.5),
             ("50 tỷ USD năm 2030", True, C_INK, 9.5),
             (" — Bộ Công Thương).", False, C_INK, 9.5)],
            [("Nhu cầu thực tế: ", True, C_INK, 9.5),
             ("Khách hàng ngày càng tìm hiểu, so sánh và đặt mua trực tuyến.", False, C_MUTED, 9.5)]
        ],
        accent=C_BLUE, title_size=11.5, space_after=3
    )
    add_accent_card(
        slide, 6.72, 1.22, 6.06, 1.15,
        "3 lỗ hổng phổ biến trên web bán laptop hiện nay",
        [
            [("1. Khó chọn: ", True, C_RED, 9.5),
             ("Bảng thông số CPU/GPU/RAM dày đặc; chatbot kịch bản cứng hay sai/bịa giá.", False, C_MUTED, 9.5)],
            [("2. Rủi ro tiền & kho: ", True, C_RED, 9.5),
             ("Nhiều người săn cùng lúc dễ bán vượt tồn; giả mạo redirect thanh toán.", False, C_MUTED, 9.5)]
        ],
        accent=C_RED, title_size=11.5, space_after=3
    )

    # 5 Highlights Bento Grid: 3 top cards + 2 wider bottom cards
    highlights = [
        ("01", "AI dùng giá & tồn thật 100%",
         "Hybrid RAG: pgvector chỉ tìm ID theo nghĩa; giá bán & tồn kho đọc trực tiếp từ catalog CSDL qua @Tool.",
         "DEMO: Admin đổi giá → Chatbot báo ngay giá mới", C_PRIMARY, C_PRIMARY_SOFT),
        ("02", "AI có rào chắn & SmartFit",
         "Guardrails chặn hỏi ngoài lề/secret và hậu kiểm giá; SmartFit chấm điểm theo trọng số động, 0đ token LLM.",
         "DEMO: Hỏi ngoài lề bị từ chối + đổi ưu tiên SmartFit", C_BLUE, C_BLUE_SOFT),
        ("03", "Không bao giờ bán vượt tồn",
         "Checkout 1 transaction khóa FOR UPDATE theo ID tăng dần chống deadlock + Idempotency-Key chống trùng đơn.",
         "DEMO: 2 tài khoản giành chiếc cuối → chỉ 1 thành công", C_GREEN, C_GREEN_SOFT),
    ]
    w3 = 3.92
    gap3 = 0.23
    for i, (num, title, desc, demo_txt, col, soft) in enumerate(highlights):
        x = 0.55 + i * (w3 + gap3)
        y = 2.55
        h = 2.15
        add_rect(slide, x, y, w3, h, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.04)
        add_rect(slide, x, y, w3, 0.055, fill=col)
        add_pill(slide, x + 0.16, y + 0.18, 0.44, 0.28, num, fill=col, text_color=C_WHITE, size=9.5)
        tf_h = add_textbox(slide, x + 0.68, y + 0.16, w3 - 0.84, 0.34)
        add_para(tf_h, title, size=11.8, color=C_INK, bold=True, space_after=0, first=True)
        tf_d = add_textbox(slide, x + 0.16, y + 0.58, w3 - 0.32, 0.96)
        add_para(tf_d, desc, size=9.6, color=C_MUTED, space_after=0, line_spacing=1.22, first=True)
        add_pill(slide, x + 0.16, y + 1.66, w3 - 0.32, 0.34, demo_txt,
                 fill=soft, text_color=col, size=8.4, bold=True)

    bottom_highlights = [
        ("04", "Thanh toán VNPay an toàn & Hoàn tiền vào ví StoreCredit",
         "Ký HMAC-SHA512 hai chiều, chỉ tin IPN server-to-server của VNPay; trang Return chỉ để hiển thị. Duyệt hoàn tiền cộng thẳng ví StoreCredit.",
         "DEMO: Thanh toán sandbox tự xác nhận · Sửa vnp_Amount trên URL → báo sai chữ ký", C_PRIMARY, C_PRIMARY_SOFT),
        ("05", "Bảo mật đa tầng, chống xung đột lợi ích & Cloudflare Edge",
         "Access JWT chỉ giữ RAM, Refresh Token xoay vòng phát hiện trộm; chặn Staff tự duyệt đơn mình; ảnh tải thẳng từ Cloudflare Worker CDN.",
         "DEMO: Staff sửa đơn mình bị chặn + gõ /admin → 403 · Ảnh tải từ Worker CDN", C_GREEN, C_GREEN_SOFT),
    ]
    w2 = 6.00
    gap2 = 0.23
    for i, (num, title, desc, demo_txt, col, soft) in enumerate(bottom_highlights):
        x = 0.55 + i * (w2 + gap2)
        y = 4.86
        h = 2.02
        add_rect(slide, x, y, w2, h, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.04)
        add_rect(slide, x, y, w2, 0.055, fill=col)
        add_pill(slide, x + 0.18, y + 0.18, 0.44, 0.28, num, fill=col, text_color=C_WHITE, size=9.5)
        tf_h = add_textbox(slide, x + 0.70, y + 0.16, w2 - 0.88, 0.32)
        add_para(tf_h, title, size=11.8, color=C_INK, bold=True, space_after=0, first=True)
        tf_d = add_textbox(slide, x + 0.18, y + 0.54, w2 - 0.36, 0.86)
        add_para(tf_d, desc, size=9.6, color=C_MUTED, space_after=0, line_spacing=1.22, first=True)
        add_pill(slide, x + 0.18, y + 1.52, w2 - 0.36, 0.34, demo_txt,
                 fill=soft, text_color=col, size=8.6, bold=True)

    set_notes(slide, """
[Slide 02 · ~40 giây · Người nói: Huy]
Thương mại điện tử Việt Nam đạt 32 tỷ USD năm 2025. Tuy nhiên người mua laptop phổ thông rất dễ ngợp vì bảng thông số dày đặc, chatbot truyền thống thì chạy kịch bản cứng dễ sai giá; còn phía vận hành khi nhiều người săn cùng lúc dễ bán âm tồn hoặc gặp rủi ro giả mạo thanh toán.
LaptopStore giải quyết bằng 5 điểm nổi bật sẽ chứng minh trực tiếp trong demo: (1) AI tư vấn dùng giá thật từ CSDL; (2) Guardrails + SmartFit chấm điểm minh bạch; (3) Checkout khóa dòng theo thứ tự không bán vượt tồn; (4) VNPay ký HMAC-SHA512 chỉ tin IPN; và (5) Bảo mật token xoay vòng kèm ảnh tải qua Cloudflare Edge.
""")


# ==============================================================================
# SLIDE 03: ARCHITECTURE & ARCHUNIT
# ==============================================================================
def build_slide_03(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_footer(slide, 3, "02 · KIẾN TRÚC MODULAR MONOLITH",
                      "Modular Monolith ép chặt bằng ArchUnit — Đủ mạnh cho giao dịch, sẵn sàng mở rộng")

    # Left: Architecture Diagram Container
    add_rect(slide, 0.55, 1.22, 7.25, 5.15, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.03)
    add_image_fit(slide, ASSETS / "diagram_02_architecture.png", 0.65, 1.32, 7.05, 4.95)

    # Bottom-left caption bar
    add_rect(slide, 0.55, 6.45, 7.25, 0.45, fill=C_BLUE_SOFT, border=C_BLUE, border_pt=0.7, radius=0.04)
    tf_cap = add_textbox(slide, 0.72, 6.53, 6.95, 0.30)
    add_para(tf_cap, [
        ("11 module nghiệp vụ + 6 gói hạ tầng ", True, C_BLUE, 9.5),
        ("· Compile target Java 21, chạy tối ưu trên ", False, C_INK, 9.5),
        ("JVM 25", True, C_INK, 9.5),
        (" · 1 PostgreSQL chung.", False, C_INK, 9.5),
    ], space_after=0, first=True)

    # Right: 3 Structured Visual Cards
    add_accent_card(
        slide, 7.98, 1.22, 4.80, 1.72,
        "Vì sao chọn Modular Monolith?",
        [
            [("1 Local Transaction: ", True, C_INK, 9.6),
             ("Checkout khóa giỏ → biến thể → coupon → trừ kho trong 1 DB transaction, không cần saga phức tạp.", False, C_MUTED, 9.5)],
            [("Sẵn sàng tách dịch vụ: ", True, C_INK, 9.6),
             ("Giao tiếp xuyên module chỉ dùng Service Contract + DTO bất biến, không dính entity.", False, C_MUTED, 9.5)],
        ],
        accent=C_PRIMARY, title_size=11.5, space_after=4
    )

    add_accent_card(
        slide, 7.98, 3.08, 4.80, 1.98,
        "6 bài test ArchUnit ép luật tự động trong CI",
        [
            [("• Cấm đụng Entity/Repo chéo: ", True, C_INK, 9.5),
             ("Xuyên module chỉ giữ ID (userId, variantId).", False, C_MUTED, 9.4)],
            [("• Ép Allowlist 1 chiều: ", True, C_INK, 9.5),
             ("payment → order; ai → catalog, order, promotion; cấm cycle.", False, C_MUTED, 9.4)],
            [("• Controller mỏng & Cart guard: ", True, C_INK, 9.5),
             ("Controller không gọi Repo; Cart không chạm persistence/web Catalog.", False, C_MUTED, 9.4)],
        ],
        accent=C_BLUE, title_size=11.5, space_after=3
    )

    add_accent_card(
        slide, 7.98, 5.20, 4.80, 1.70,
        "Kỷ luật Dữ liệu & Flyway (28 Versions)",
        [
            [("• Ownership tồn kho: ", True, C_GREEN, 9.5),
             ("Chỉ module inventory được sửa quantity (Propagation.MANDATORY) + ghi sổ cái stock_movements.", False, C_MUTED, 9.4)],
            [("• Flyway V1..V28: ", True, C_INK, 9.5),
             ("ddl-auto=validate, tiền NUMERIC(19,2), giờ TIMESTAMPTZ UTC.", False, C_MUTED, 9.4)],
        ],
        accent=C_GREEN, title_size=11.5, space_after=3
    )

    set_notes(slide, """
[Slide 03 · ~40 giây · Người nói: Kiệt]
Nhóm chọn Modular Monolith với 11 module nghiệp vụ và 6 gói hạ tầng dùng chung một PostgreSQL 17, chạy trên JVM 25. Nhờ dùng chung DB, luồng checkout khóa giỏ, khóa biến thể và giữ coupon trong đúng một transaction cục bộ, tránh phức tạp của microservices.
Để kiến trúc không bị phá vỡ theo thời gian, 6 bài test ArchUnit tự động ép ranh giới mỗi khi chạy CI: cấm import entity hay repository của module khác, ép đúng allowlist phụ thuộc và không cho phép vòng lặp. Mọi thay đổi tồn kho đều đi qua inventory kèm sổ cái stock_movements, và 28 phiên bản Flyway quản lý schema bất biến.
""")


# ==============================================================================
# SLIDE 04: SPRING AI HYBRID RAG & GUARDRAILS
# ==============================================================================
def build_slide_04(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_footer(slide, 4, "03 · SPRING AI 2.0.2 · HYBRID RAG",
                      "Spring AI thực chiến: Vector tìm theo nghĩa — Giá & tồn đọc sống từ CSDL")

    # Left: Spring AI Hybrid RAG diagram
    add_rect(slide, 0.55, 1.22, 7.20, 4.35, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.03)
    add_image_fit(slide, ASSETS / "diagram_03_spring_ai_rag.png", 0.63, 1.28, 7.04, 4.23)

    # Bottom-left 3-metric guardrail bar
    stats = [
        ("10 / 30 req/phút", "Rate limit theo IP thật (Guest / User)", C_PRIMARY, C_PRIMARY_SOFT),
        ("50K / 1M token", "Quota ngày (User / Toàn hệ thống)", C_BLUE, C_BLUE_SOFT),
        ("≤4 vòng · ≤8 tools · 10s", "Chặn lặp vô hạn & timeout AI_ENABLED", C_GREEN, C_GREEN_SOFT),
    ]
    sx = 0.55
    sw = 2.30
    for big, sub, col, soft in stats:
        add_rect(slide, sx, 5.72, sw, 1.16, fill=soft, border=col, border_pt=0.8, radius=0.04)
        tf_s = add_textbox(slide, sx + 0.12, 5.82, sw - 0.24, 0.96)
        add_para(tf_s, big, size=12.5, color=col, bold=True, align=PP_ALIGN.CENTER, space_after=4, first=True)
        add_para(tf_s, sub, size=8.8, color=C_INK, align=PP_ALIGN.CENTER, space_after=0, line_spacing=1.18)
        sx += sw + 0.15

    # Right: 4 concise stacked cards
    add_accent_card(
        slide, 7.93, 1.22, 4.85, 1.32,
        "1. Tự đồng bộ Embedding qua DB Trigger (V23)",
        [
            [("Admin sửa sản phẩm → Trigger ", False, C_MUTED, 9.4),
             ("ai_capture_product_change", True, C_INK, 9.4),
             (" tự đẩy job; Worker nền (~10s, batch 8) gọi ", False, C_MUTED, 9.4),
             ("gemini-embedding-001 (3072-d)", True, C_PRIMARY, 9.4),
             (" lưu vào pgvector (V15).", False, C_MUTED, 9.4)]
        ],
        accent=C_PRIMARY, title_size=11.0, space_after=2
    )

    add_accent_card(
        slide, 7.93, 2.66, 4.85, 1.48,
        "2. DeepSeek + 9 @Tool chỉ-đọc (ChatbotTools)",
        [
            [("deepseek-flash", True, C_BLUE, 9.4),
             (" (tắt thinking giảm độ trễ) gọi 9 tool: tìm sản phẩm, ngữ nghĩa, tổng kho, chi tiết SKU, khuyến mãi & đơn cá nhân (", False, C_MUTED, 9.4),
             ("userId từ ToolContext", True, C_INK, 9.4),
             (").", False, C_MUTED, 9.4)],
            [("Fallback tự động: ", True, C_GREEN, 9.4),
             ("Gemini/pgvector lỗi → chuyển sang SQL.", False, C_MUTED, 9.4)]
        ],
        accent=C_BLUE, title_size=11.0, space_after=2
    )

    add_accent_card(
        slide, 7.93, 4.26, 4.85, 1.34,
        "3. LaduxGuardrails: Chặn 2 chiều Input & Output",
        [
            [("Tiền kiểm: ", True, C_RED, 9.4),
             ("Từ chối hỏi ngoài lề, đòi system prompt / JWT secret.", False, C_MUTED, 9.4)],
            [("Hậu kiểm: ", True, C_RED, 9.4),
             ("Bác bỏ ngay nếu AI tự bịa ", False, C_MUTED, 9.4),
             ("UNVERIFIED_PRICE / QUANTITY / ORDER_CODE", True, C_INK, 9.0),
             (" chưa qua tool.", False, C_MUTED, 9.4)]
        ],
        accent=C_RED, title_size=11.0, space_after=2
    )

    add_accent_card(
        slide, 7.93, 5.72, 4.85, 1.16,
        "4. Kiến trúc chỉ-đọc & Bộ nhớ hội thoại giới hạn",
        [
            [("AI tuyệt đối không ghi dữ liệu nghiệp vụ. Tham số tool giới hạn ", False, C_MUTED, 9.4),
             ("4096 ký tự", True, C_INK, 9.4),
             ("; ", False, C_MUTED, 9.4),
             ("BoundedChatMemoryRepository", True, C_INK, 9.3),
             (" giữ ngữ cảnh gọn nhẹ.", False, C_MUTED, 9.4)]
        ],
        accent=C_GREEN, title_size=11.0, space_after=2
    )

    set_notes(slide, """
[Slide 04 · ~45 giây · Người nói: Huy]
Để chatbot không bị lỗi 'ảo giá' hay bịa thông số, nhóm thiết kế Hybrid RAG với Spring AI 2.0.2 gồm hai luồng tách bạch.
Luồng nền: mỗi khi admin sửa giá hay cấu hình, Trigger PostgreSQL tự ghi job vào hàng đợi để worker nền (~10 giây) gọi Gemini tạo vector 3072 chiều cập nhật pgvector, hoàn toàn tự động.
Luồng hỏi đáp: pgvector chỉ trả về ID sản phẩm phù hợp ngữ cảnh; còn giá bán và tồn kho thật do DeepSeek gọi qua 9 @Tool chỉ-đọc lấy trực tiếp từ catalog. Nếu Gemini hoặc pgvector gặp lỗi, hệ thống tự fallback sang SQL. Cuối cùng, lớp LaduxGuardrails kiểm tra hai chiều: chặn hỏi secret/ngoài lề và bác bỏ mọi câu trả lời tự bịa giá hoặc số lượng chưa qua tool, kết hợp rate limit 10–30 lượt/phút và quota 50k token mỗi user/ngày.
""")


# ==============================================================================
# SLIDE 05: SMARTFIT ENGINE
# ==============================================================================
def build_slide_05(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_footer(slide, 5, "04 · SMARTFIT ENGINE · EXPLAINABLE SCORING",
                      "SmartFit: Chấm điểm minh bạch theo trọng số động — Phản hồi <50ms & 0đ LLM")

    # Left top: Dynamic Weights Table
    add_rect(slide, 0.55, 1.22, 5.75, 2.75, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.03)
    tf_wt = add_textbox(slide, 0.72, 1.30, 5.4, 0.34)
    add_para(tf_wt, "Ma trận trọng số động theo ưu tiên khách chọn", size=11.5, color=C_INK, bold=True, first=True)

    rows, cols = 5, 5
    tbl_shape = slide.shapes.add_table(rows, cols, Inches(0.72), Inches(1.68), Inches(5.40), Inches(2.12))
    tbl = tbl_shape.table
    col_widths = [1.56, 0.96, 0.96, 0.96, 0.96]
    for idx, cw in enumerate(col_widths):
        tbl.columns[idx].width = Inches(cw)

    headers = ["Ưu tiên", "Mục đích", "Ngân sách", "Bộ nhớ", "Di động"]
    data = [
        ["Mặc định (gốc)", "40%", "25%", "20%", "15%"],
        ["Hiệu năng (PERF)", "50%", "15%", "25%", "10%"],
        ["Giá trị (VALUE)", "35%", "40%", "15%", "10%"],
        ["Di động (MOBILITY)", "30%", "20%", "15%", "35%"],
    ]
    for c_idx, h_txt in enumerate(headers):
        cell = tbl.cell(0, c_idx)
        cell.fill.solid()
        cell.fill.fore_color.rgb = C_INK
        cell.vertical_anchor = MSO_ANCHOR.MIDDLE
        p = cell.text_frame.paragraphs[0]
        p.alignment = PP_ALIGN.LEFT if c_idx == 0 else PP_ALIGN.CENTER
        r = p.add_run()
        r.text = h_txt
        r.font.name = FONT
        r.font.size = Pt(9.2)
        r.font.bold = True
        r.font.color.rgb = C_WHITE

    highlights_cell = {(2, 1): C_PRIMARY, (3, 2): C_BLUE, (4, 4): C_GREEN}
    for r_idx, row_vals in enumerate(data, start=1):
        bg = C_PRIMARY_SOFT if r_idx == 1 else (C_WHITE if r_idx % 2 == 0 else C_LIGHT_BG)
        for c_idx, val in enumerate(row_vals):
            cell = tbl.cell(r_idx, c_idx)
            cell.fill.solid()
            cell.fill.fore_color.rgb = bg
            cell.vertical_anchor = MSO_ANCHOR.MIDDLE
            p = cell.text_frame.paragraphs[0]
            p.alignment = PP_ALIGN.LEFT if c_idx == 0 else PP_ALIGN.CENTER
            r = p.add_run()
            r.text = val
            r.font.name = FONT
            r.font.size = Pt(9.4)
            is_hi = (r_idx, c_idx) in highlights_cell
            r.font.bold = (c_idx == 0 or is_hi)
            r.font.color.rgb = highlights_cell.get((r_idx, c_idx), C_INK)

    # Left middle & bottom cards
    add_accent_card(
        slide, 0.55, 4.12, 5.75, 1.38,
        "Pipeline lọc & chấm điểm (SmartFitService)",
        [
            [("1. Lọc: ", True, C_INK, 9.5), ("Top 500 SKU đang bán, còn hàng, ≤ ngân sách & đạt RAM/SSD tối thiểu.", False, C_MUTED, 9.4)],
            [("2. Chuẩn hóa theo mục đích: ", True, C_INK, 9.5), ("Đặt mốc riêng cho Lập trình, Gaming, Đồ họa (32GB/1TB) & Văn phòng; mỗi mẫu máy chỉ giữ 1 cấu hình điểm cao nhất.", False, C_MUTED, 9.4)],
        ],
        accent=C_BLUE, title_size=11.0, space_after=3
    )

    add_accent_card(
        slide, 0.55, 5.62, 5.75, 1.26,
        "Giá trị thực dụng: Tốc độ & Dự phòng cho AI",
        [
            [("• 0 token LLM · Phản hồi <50ms: ", True, C_GREEN, 9.5), ("Chạy thuần logic Java từ dữ liệu catalog, là phương án fallback tức thì khi DeepSeek/Gemini quá tải. Giá/tồn luôn kiểm tra lại khi checkout.", False, C_MUTED, 9.4)],
        ],
        accent=C_GREEN, title_size=11.0, space_after=2
    )

    # Right: SmartFit Diagram + Explainable Callout
    add_rect(slide, 6.48, 1.22, 6.30, 4.26, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.03)
    add_image_fit(slide, ASSETS / "diagram_04_smartfit_engine.png", 6.56, 1.28, 6.14, 4.14)

    add_accent_card(
        slide, 6.48, 5.62, 6.30, 1.26,
        "Explainable Output: Minh bạch cả điểm mạnh lẫn đánh đổi",
        [
            [("• reasons[]: ", True, C_GREEN, 9.5), ("Giá dư ngân sách (≤80%), CPU nhận diện, RAM/SSD đạt mốc, GPU rời, nhẹ ≤1,6 kg.", False, C_MUTED, 9.4)],
            [("• tradeoffs[] & Disclaimer: ", True, C_AMBER, 9.5), ("Chỉ rõ thiếu GPU/nặng >1,6 kg; không suy đoán giờ pin hay benchmark.", False, C_MUTED, 9.4)],
        ],
        accent=C_PRIMARY, title_size=11.0, space_after=2
    )

    set_notes(slide, """
[Slide 05 · ~35 giây · Người nói: Huy]
Song song với chatbot, nhóm xây dựng SmartFit dành cho khách hàng thích chọn nhanh theo tiêu chí rõ ràng mà không cần chờ LLM.
SmartFit lọc 500 cấu hình còn hàng trong ngân sách, rồi chấm điểm theo 4 trọng số tự động biến thiên theo ưu tiên: mặc định là 40-25-20-15, chuyển sang Hiệu năng thì mục đích tăng lên 50%, chọn Di động thì di động nhảy lên 35%.
Điểm ăn tiền là tính minh bạch: mọi gợi ý đều trả ra điểm số kèm Lý do phù hợp và Đánh đổi trung thực — tuyệt đối không thổi phồng hay đoán mò thời lượng pin. Vì chạy thuần Java, SmartFit phản hồi dưới 50 mili-giây, tốn 0 token và làm phương án dự phòng tức thì cho chatbot.
""")


# ==============================================================================
# SLIDE 06: CLOUDFLARE R2 + WORKER CDN & RAILWAY
# ==============================================================================
def build_slide_06(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_footer(slide, 6, "05 · CLOUDFLARE R2 + EDGE WORKER CDN & RAILWAY",
                      "Cloudflare Edge CDN + Railway Private Cloud: Tải ảnh tận biên, bảo mật từ lớp mạng")

    # Left: Cloud Topology Diagram
    add_rect(slide, 0.55, 1.22, 7.15, 4.48, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.03)
    add_image_fit(slide, ASSETS / "diagram_05_cloudflare_edge.png", 0.63, 1.28, 6.99, 4.36)

    # Bottom-left highlight pills
    add_rect(slide, 0.55, 5.84, 7.15, 1.04, fill=C_PRIMARY_SOFT, border=C_PRIMARY, border_pt=0.8, radius=0.04)
    tf_cf = add_textbox(slide, 0.72, 5.93, 6.82, 0.88)
    add_para(tf_cf, [
        ("Tại sao đẩy media qua Cloudflare Edge? ", True, C_PRIMARY, 10.2),
        ("API Spring Boot không phải phục vụ file tĩnh → tiết kiệm RAM/CPU, ", False, C_INK, 9.8),
        ("0đ phí băng thông (Zero Egress)", True, C_INK, 9.8),
        (", trình duyệt tải ảnh trực tiếp từ Edge Worker ", False, C_INK, 9.8),
        ("laptopstore-media.ladux-media.workers.dev.", True, C_BLUE, 9.5),
    ], space_after=0, line_spacing=1.22, first=True)

    # Right: 4 stacked detail cards
    add_accent_card(
        slide, 7.88, 1.22, 4.90, 1.38,
        "1. R2 Bucket Private & Edge Cache (media-worker.mjs)",
        [
            [("• Tắt r2.dev public: ", True, C_INK, 9.4), ("Mọi request qua Worker; cache tại biên ", False, C_MUTED, 9.3),
             ("s-maxage=86400", True, C_INK, 9.3), (" + ", False, C_MUTED, 9.3),
             ("ctx.waitUntil", True, C_INK, 9.3), (".", False, C_MUTED, 9.3)],
            [("• Chẩn đoán tức thì: ", True, C_GREEN, 9.4), ("Trả header ", False, C_MUTED, 9.3),
             ("X-Media-Cache: HIT / MISS", True, C_GREEN, 9.3), (" trên response.", False, C_MUTED, 9.3)],
        ],
        accent=C_PRIMARY, title_size=11.0, space_after=2
    )

    add_accent_card(
        slide, 7.88, 2.72, 4.90, 1.38,
        "2. Bảo mật tận biên (Edge Security)",
        [
            [("• Path Guard: ", True, C_RED, 9.4), ("Chặn .., %2f, ký tự điều khiển; chỉ cho phép ", False, C_MUTED, 9.3),
             ("uploads/products | images | docs", True, C_INK, 9.1), (" & whitelist MIME.", False, C_MUTED, 9.3)],
            [("• Chống XSS ảnh SVG: ", True, C_RED, 9.4), ("Ép ", False, C_MUTED, 9.3),
             ("CSP: default-src 'none'; sandbox", True, C_INK, 9.1), (" + nosniff.", False, C_MUTED, 9.3)],
        ],
        accent=C_RED, title_size=11.0, space_after=2
    )

    add_accent_card(
        slide, 7.88, 4.22, 4.90, 1.28,
        "3. Tích hợp Backend gọn nhẹ & Rollback an toàn",
        [
            [("AWS S3 SDK 2.59.15 (", False, C_MUTED, 9.3), ("UrlConnectionHttpClient", True, C_INK, 9.2),
             (", timeout 3s). Upload R2 lỗi → ", False, C_MUTED, 9.3), ("rollback catalog", True, C_INK, 9.3),
             ("; dọn draft R2 sau 7 ngày; tắt nhanh bằng ", False, C_MUTED, 9.3),
             ("MEDIA_R2_ENABLED=false", True, C_PRIMARY, 9.1), (".", False, C_MUTED, 9.3)],
        ],
        accent=C_BLUE, title_size=11.0, space_after=2
    )

    add_accent_card(
        slide, 7.88, 5.62, 4.90, 1.26,
        "4. Railway & Docker Multi-stage chuẩn Production",
        [
            [("Build JDK 25 → Runtime ", False, C_MUTED, 9.3), ("JRE 25 Alpine (non-root spring)", True, C_INK, 9.3),
             (", giới hạn RAM ", False, C_MUTED, 9.3), ("MaxRAMPercentage=75%", True, C_INK, 9.1),
             (". Postgres ẩn trong private network; Caddy :8080 proxy /api/v1 & /oauth2.", False, C_MUTED, 9.3)],
        ],
        accent=C_GREEN, title_size=11.0, space_after=2
    )

    set_notes(slide, """
[Slide 06 · ~40 giây · Người nói: Kiệt]
Về hạ tầng media và triển khai thật, nhóm không để Spring Boot phục vụ ảnh vì tốn RAM và băng thông. Toàn bộ ảnh lưu trên Cloudflare R2 private (tắt public r2.dev), phân phối qua Cloudflare Edge Worker.
Worker này vừa cache ảnh tại biên (trả header X-Media-Cache HIT/MISS, 0đ phí egress), vừa chặn Path Traversal và gắn Content-Security-Policy sandbox chống XSS qua file SVG. Phía Backend dùng AWS SDK S3 bản nhẹ: đẩy R2 lỗi là rollback catalog ngay và tự dọn ảnh nháp sau 7 ngày. Toàn hệ thống đóng gói Docker multi-stage chạy JRE 25 non-root trên mạng private của Railway.
""")


# ==============================================================================
# SLIDE 07: MULTI-LAYER SECURITY & TOKEN ROTATION
# ==============================================================================
def build_slide_07(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_footer(slide, 7, "06 · BẢO MẬT ĐA TẦNG & PHÂN QUYỀN",
                      "Bảo mật đa tầng: Chống XSS, phát hiện trộm Token & chống xung đột lợi ích")

    # Left: Security Architecture Diagram
    add_rect(slide, 0.55, 1.22, 6.95, 4.45, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.03)
    add_image_fit(slide, ASSETS / "diagram_06_security_defense.png", 0.63, 1.28, 6.79, 4.33)

    # Bottom-left Axios queue highlight
    add_rect(slide, 0.55, 5.80, 6.95, 1.08, fill=C_BLUE_SOFT, border=C_BLUE, border_pt=0.8, radius=0.04)
    tf_ax = add_textbox(slide, 0.72, 5.89, 6.62, 0.90)
    add_para(tf_ax, [
        ("Đồng bộ mượt với Frontend (Axios Interceptor): ", True, C_BLUE, 10.0),
        ("Khi nhiều API gọi song song cùng gặp lỗi 401 hết hạn, hàng đợi ", False, C_INK, 9.5),
        ("failedQueue + isRefreshing", True, C_INK, 9.5),
        (" gom tất cả lại và chỉ gọi ", False, C_INK, 9.5),
        ("/auth/refresh", True, C_PRIMARY, 9.5),
        (" đúng 1 lần duy nhất — ăn khớp tuyệt đối với cơ chế xoay vòng 1-lần phía Backend.", False, C_INK, 9.5),
    ], space_after=0, line_spacing=1.22, first=True)

    # Right: 4 Security Cards
    add_accent_card(
        slide, 7.68, 1.22, 5.10, 1.32,
        "1. Access Token 15 phút — Chỉ nằm trong RAM",
        [
            [("Tuyệt đối ", False, C_MUTED, 9.4), ("không lưu localStorage", True, C_RED, 9.4),
             (" để triệt tiêu XSS đánh cắp token. Mỗi request đều nạp lại quyền & trạng thái từ DB qua ", False, C_MUTED, 9.4),
             ("CustomUserDetailsService", True, C_INK, 9.3), (" (", False, C_MUTED, 9.4),
             ("token_version", True, C_INK, 9.3), (") → khóa tài khoản có hiệu lực ngay.", False, C_MUTED, 9.4)],
        ],
        accent=C_BLUE, title_size=11.0, space_after=2
    )

    add_accent_card(
        slide, 7.68, 2.66, 5.10, 1.44,
        "2. Refresh Token 7 ngày — Xoay vòng & Thu hồi cả họ",
        [
            [("Cookie ", False, C_MUTED, 9.4), ("HttpOnly · SameSite=Lax · Secure(prod)", True, C_INK, 9.3),
             (" (JS không đọc được). DB chỉ lưu bản băm ", False, C_MUTED, 9.4), ("SHA-256", True, C_INK, 9.4),
             (" + family_id.", False, C_MUTED, 9.4)],
            [("Phát hiện đánh cắp: ", True, C_RED, 9.4),
             ("Ai tái dùng token cũ (used_at != null) → thu hồi cả family ngay (", False, C_MUTED, 9.3),
             ("401 TOKEN_REUSE_DETECTED", True, C_RED, 9.0), (").", False, C_MUTED, 9.3)],
        ],
        accent=C_PRIMARY, title_size=11.0, space_after=2
    )

    add_accent_card(
        slide, 7.68, 4.22, 5.10, 1.28,
        "3. Phân quyền 3 cấp (RBAC) & Chống leo thang",
        [
            [("USER (1) < STAFF (2) < ADMIN (3)", True, C_INK, 9.5),
             (" trên các vùng /me, /staff, /admin. Chỉ được gán quyền thấp hơn mình → ", False, C_MUTED, 9.4),
             ("không ai tự nâng cấp lên ADMIN qua API.", True, C_GREEN, 9.4)],
        ],
        accent=C_GREEN, title_size=11.0, space_after=2
    )

    add_accent_card(
        slide, 7.68, 5.62, 5.10, 1.26,
        "4. Chống xung đột lợi ích & Bảo vệ toàn diện",
        [
            [("• Chống tự xử lý đơn mình: ", True, C_RED, 9.4),
             ("Staff/Admin thao tác đơn chính mình → ", False, C_MUTED, 9.3),
             ("403 SELF_ORDER_OPERATION_FORBIDDEN", True, C_RED, 8.9), (".", False, C_MUTED, 9.3)],
            [("• Chuẩn auth: ", True, C_INK, 9.4),
             ("BCrypt + Google OAuth2 (Authorization Code) + Email OTP + tắt Swagger prod.", False, C_MUTED, 9.3)],
        ],
        accent=C_RED, title_size=11.0, space_after=2
    )

    set_notes(slide, """
[Slide 07 · ~40 giây · Người nói: Huy / Đông]
Về bảo mật phiên đăng nhập: Access token chỉ sống 15 phút và chỉ giữ trong RAM trình duyệt, không lưu localStorage để chống XSS. Khi nhiều API cùng gặp 401, Axios interceptor gom lại vào hàng đợi để gọi /auth/refresh đúng một lần.
Refresh token 7 ngày nằm trong cookie HttpOnly, DB chỉ lưu bản băm SHA-256 kèm family_id. Mỗi lần dùng là xoay token mới; nếu kẻ gian tái sử dụng token cũ, hệ thống lập tức thu hồi toàn bộ họ token của phiên đó. Ngoài ra, token_version giúp khóa tài khoản có hiệu lực tức thì, phân quyền 3 cấp không cho phép leo thang lên ADMIN, và nhân viên bị chặn tuyệt đối không được thao tác đơn của chính mình.
""")


# ==============================================================================
# SLIDE 08: ATOMIC CHECKOUT, STATE MACHINE & OPERATIONS ECOSYSTEM
# ==============================================================================
def build_slide_08(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_footer(slide, 8, "07 · CHECKOUT NGUYÊN TỬ & VẬN HÀNH KHÉP KÍN",
                      "Một Transaction giữ sạch tồn kho — Máy trạng thái khóa chặt vòng đời đơn hàng")

    # Top container: 6-step Atomic Checkout
    add_rect(slide, 0.55, 1.20, 12.23, 2.52, fill=C_WHITE, border=C_PRIMARY, border_pt=1.1, radius=0.03)
    add_pill(slide, 0.72, 1.32, 7.65, 0.30,
             "6 BƯỚC CHECKOUT TRONG 1 @Transactional — LỖI Ở BẤT KỲ BƯỚC NÀO → ROLLBACK TOÀN BỘ",
             fill=C_PRIMARY_SOFT, text_color=C_PRIMARY, size=9.2, bold=True)

    steps = [
        ("01", "Idempotency", "UNIQUE (user_id, key): trùng trả đơn cũ, khác nội dung báo 409 Conflict.", C_BLUE),
        ("02", "Khóa giỏ hàng", "lockAndGetCheckoutCart lấy đúng snapshot các món khách đã chọn.", C_INK),
        ("03", "Khóa biến thể", "SELECT ... FOR UPDATE theo ID tăng dần → triệt tiêu Deadlock.", C_PRIMARY),
        ("04", "Giữ Coupon", "Giữ 1 lượt ACTIVE chống vượt hạn mức; hủy đơn tự động RELEASED.", C_BLUE),
        ("05", "Trừ tồn kho", "Qua inventory + ghi sổ cái stock_movements (operation_key UNIQUE).", C_GREEN),
        ("06", "Tạo đơn & Mail", "Lưu giá/tên snapshot; gửi email ở pha AFTER_COMMIT (không gửi thư ảo).", C_PRIMARY),
    ]
    sw = 1.86
    sgap = 0.14
    for idx, (snum, stitle, sdesc, scol) in enumerate(steps):
        sx = 0.72 + idx * (sw + sgap)
        sy = 1.74
        sh = 1.82
        add_rect(slide, sx, sy, sw, sh, fill=C_LIGHT_BG, border=C_BORDER, border_pt=0.8, radius=0.04)
        add_pill(slide, sx + 0.12, sy + 0.12, 0.42, 0.25, snum, fill=scol, text_color=C_WHITE, size=8.8)
        tf_st = add_textbox(slide, sx + 0.12, sy + 0.43, sw - 0.24, 0.32)
        add_para(tf_st, stitle, size=10.5, color=C_INK, bold=True, space_after=0, first=True)
        tf_sd = add_textbox(slide, sx + 0.12, sy + 0.78, sw - 0.24, 0.94)
        add_para(tf_sd, sdesc, size=8.7, color=C_MUTED, space_after=0, line_spacing=1.18, first=True)

    # Bottom Left: OrderStateMachine
    add_rect(slide, 0.55, 3.88, 6.30, 3.00, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.03)
    add_rect(slide, 0.55, 3.88, 6.30, 0.055, fill=C_BLUE)
    tf_sm = add_textbox(slide, 0.73, 4.02, 5.95, 0.34)
    add_para(tf_sm, "Máy trạng thái đơn hàng (OrderStateMachine)", size=12.0, color=C_INK, bold=True, first=True)

    # Row 1 state flow pills
    row1_states = [
        ("Mới tạo", C_LIGHT_BG, C_INK),
        ("Chờ TT / Chờ XN", C_AMBER_SOFT, C_AMBER),
        ("Đã xác nhận", C_BLUE_SOFT, C_BLUE),
        ("Đóng gói", C_BLUE_SOFT, C_BLUE),
    ]
    px = 0.73
    for idx, (st, bg, fg) in enumerate(row1_states):
        pw = 1.28 if idx != 1 else 1.52
        add_pill(slide, px, 4.46, pw, 0.34, st, fill=bg, text_color=fg, size=8.8, bold=True, border=fg)
        px += pw + 0.10

    row2_states = [
        ("Đang giao", C_PRIMARY_SOFT, C_PRIMARY),
        ("Đã giao", C_GREEN_SOFT, C_GREEN),
        ("Trả hàng", C_AMBER_SOFT, C_AMBER),
        ("Hủy / Giao thất bại", C_RED_SOFT, C_RED),
    ]
    px = 0.73
    for idx, (st, bg, fg) in enumerate(row2_states):
        pw = 1.66 if idx == 3 else 1.32
        add_pill(slide, px, 4.92, pw, 0.34, st, fill=bg, text_color=fg, size=8.8, bold=True, border=fg)
        px += pw + 0.10

    tf_rules = add_textbox(slide, 0.73, 5.40, 5.95, 1.38)
    add_para(tf_rules, [
        ("• Giao lại tối đa 3 lần: ", True, C_INK, 9.5),
        ("DELIVERY_FAILED → SHIPPING bị chặn khi >= 3 lượt.", False, C_MUTED, 9.4),
    ], space_after=4, first=True)
    add_para(tf_rules, [
        ("• Đơn online phải xác nhận qua IPN: ", True, C_INK, 9.5),
        ("Staff không được bấm xác nhận tay; quá ", False, C_MUTED, 9.4),
        ("15 phút", True, C_PRIMARY, 9.5),
        (" chưa trả tự hủy.", False, C_MUTED, 9.4),
    ], space_after=4)
    add_para(tf_rules, [
        ("• Khách tự hủy có giới hạn: ", True, C_INK, 9.5),
        ("Chỉ hủy được khi còn Chờ thanh toán hoặc Chờ xác nhận.", False, C_MUTED, 9.4),
    ], space_after=0)

    # Bottom Right: Closed-loop Operations Ecosystem
    add_rect(slide, 7.03, 3.88, 5.75, 3.00, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.03)
    add_rect(slide, 7.03, 3.88, 5.75, 0.055, fill=C_GREEN)
    tf_op = add_textbox(slide, 7.21, 4.02, 5.40, 0.34)
    add_para(tf_op, "Hệ sinh thái vận hành khép kín & Sổ cái kiểm toán", size=12.0, color=C_INK, bold=True, first=True)

    tf_opb = add_textbox(slide, 7.21, 4.44, 5.40, 2.34)
    add_para(tf_opb, [
        ("• Sổ cái tồn kho (stock_movements): ", True, C_GREEN, 9.8),
        ("Mọi biến động bán/hủy/trả/nhập hàng/điều chỉnh đều ghi delta, số trước/sau, người làm & ", False, C_MUTED, 9.4),
        ("operation_key UNIQUE", True, C_INK, 9.3), (".", False, C_MUTED, 9.4),
    ], space_after=6, line_spacing=1.18, first=True)
    add_para(tf_opb, [
        ("• Nhập hàng (procurement): ", True, C_BLUE, 9.8),
        ("Quản lý NCC, phiếu nhập DRAFT → RECEIVED; nhận hàng tăng tồn idempotent, chặn ", False, C_MUTED, 9.4),
        ("OVER_RECEIVE", True, C_INK, 9.2), (".", False, C_MUTED, 9.4),
    ], space_after=6, line_spacing=1.18)
    add_para(tf_opb, [
        ("• Tích điểm Loyalty (promotion): ", True, C_PRIMARY, 9.8),
        ("Cộng điểm khi DELIVERED, đổi coupon cá nhân, tự hoàn (clamp) điểm khi RETURNED.", False, C_MUTED, 9.4),
    ], space_after=6, line_spacing=1.18)
    add_para(tf_opb, [
        ("• Đánh giá sau mua (review): ", True, C_INK, 9.8),
        ("Chỉ đánh giá khi đơn DELIVERED (1 review/item); Staff ẩn/hiện kèm lý do audit.", False, C_MUTED, 9.4),
    ], space_after=0, line_spacing=1.18)

    set_notes(slide, """
[Slide 08 · ~40 giây · Người nói: Khang]
Khi nhiều khách cùng đặt chiếc laptop cuối cùng, quy trình checkout 6 bước chạy trong đúng một @Transactional: kiểm tra Idempotency-Key chống đặt trùng; khóa giỏ; khóa biến thể bằng SELECT FOR UPDATE theo thứ tự ID tăng dần để triệt tiêu deadlock; giữ một lượt coupon; trừ tồn kho qua inventory kèm sổ cái; rồi lưu đơn với giá snapshot tại thời điểm mua. Lỗi ở bất kỳ đâu sẽ rollback sạch sẽ, và email xác nhận chỉ gửi ở pha AFTER_COMMIT.
Vòng đời đơn đi qua OrderStateMachine chặt chẽ: giao thất bại tối đa 3 lần, đơn online quá 15 phút tự hủy, đồng bộ khép kín với nhập hàng procurement, tích điểm loyalty và đánh giá sau khi đã giao.
""")


# ==============================================================================
# SLIDE 09: VNPAY, STORECREDIT & CI/CD QUALITY GATE
# ==============================================================================
def build_slide_09(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header_footer(slide, 9, "08 · THANH TOÁN VNPAY & CHẤT LƯỢNG CI/CD",
                      "Thanh toán tin vào chữ ký máy chủ — Chất lượng khóa chặt bằng CI tự động")

    # Left Top: VNPay Sequence Diagram
    add_rect(slide, 0.55, 1.22, 6.45, 3.35, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.03)
    add_image_fit(slide, ASSETS / "diagram_07_vnpay_ipn.png", 0.63, 1.27, 6.29, 3.25)

    # Left Bottom: VNPay & StoreCredit Security Card
    add_accent_card(
        slide, 0.55, 4.70, 6.45, 2.18,
        "An toàn Thanh toán VNPay & Ví hoàn tiền StoreCredit",
        [
            [("• Ký số hai chiều HMAC-SHA512: ", True, C_INK, 9.5),
             ("Tham số sắp theo TreeMap, so sánh chữ ký hằng thời gian (", False, C_MUTED, 9.3),
             ("MessageDigest.isEqual", True, C_INK, 9.2), (") chống timing attack.", False, C_MUTED, 9.3)],
            [("• Chỉ IPN server-to-server đổi PAID: ", True, C_GREEN, 9.5),
             ("Trang Return qua trình duyệt chỉ hiển thị (chống sửa vnp_Amount URL). ", False, C_MUTED, 9.3),
             ("provider_transaction_id UNIQUE", True, C_INK, 9.2), (" chặn ghi kép.", False, C_MUTED, 9.3)],
            [("• Hoàn tiền vào ví StoreCredit: ", True, C_PRIMARY, 9.5),
             ("Admin duyệt → cộng thẳng ví (Propagation.MANDATORY), dùng ngay cho đơn sau; hủy đơn đã trả idempotent chống hoàn 2 lần.", False, C_MUTED, 9.3)],
        ],
        accent=C_GREEN, title_size=11.2, space_after=3
    )

    # Right Top: 2x2 Big Metric Tiles
    metrics = [
        ("92", "File test Backend", "JUnit 5 · Mockito · MockMvc · Testcontainers", C_PRIMARY, C_PRIMARY_SOFT),
        ("6", "Test kiến trúc ArchUnit", "Tự chặn vi phạm ranh giới & cycle", C_BLUE, C_BLUE_SOFT),
        ("37", "File test Frontend", "Vitest + React Testing Library", C_GREEN, C_GREEN_SOFT),
        ("2", "Bộ Playwright E2E", "Luồng mua hàng & Vận hành trên Chromium", C_PRIMARY, C_PRIMARY_SOFT),
    ]
    mw, mh = 2.72, 1.28
    for idx, (num, lbl, sub, col, soft) in enumerate(metrics):
        col_i = idx % 2
        row_i = idx // 2
        mx = 7.18 + col_i * (mw + 0.16)
        my = 1.22 + row_i * (mh + 0.14)
        add_rect(slide, mx, my, mw, mh, fill=C_WHITE, border=C_BORDER, border_pt=0.9, radius=0.04)
        add_rect(slide, mx, my, mw, 0.05, fill=col)
        tf_m = add_textbox(slide, mx + 0.14, my + 0.12, mw - 0.28, mh - 0.18)
        add_para(tf_m, [
            (num + "  ", True, col, 24),
            (lbl, True, C_INK, 10.5),
        ], space_after=3, line_spacing=1.05, first=True)
        add_para(tf_m, sub, size=8.8, color=C_MUTED, space_after=0, line_spacing=1.18)

    # Right Bottom: CI/CD Pipeline Card
    add_accent_card(
        slide, 7.18, 4.08, 5.60, 2.80,
        "GitHub Actions CI — 2 Job Song Song, Xanh mới Merge",
        [
            [("1. Job Backend (Postgres 17 + Java 25):", True, C_PRIMARY, 9.8)],
            [("   Chạy ", False, C_MUTED, 9.4), ("./mvnw -B verify", True, C_INK, 9.4),
             (" kiểm tra toàn bộ Unit, MockMvc, Testcontainers DB thật & 6 ArchUnit tests.", False, C_MUTED, 9.4)],
            [("2. Job Frontend (Node 22 + Chromium):", True, C_BLUE, 9.8)],
            [("   Chạy ", False, C_MUTED, 9.4), ("Vitest → tsc -b && vite build → Playwright E2E", True, C_INK, 9.3),
             (" xác minh full-stack không lỗi type hay vỡ luồng UI.", False, C_MUTED, 9.4)],
            [("3. Release Gate: ", True, C_GREEN, 9.8),
             ("Xanh cả 2 job mới được merge vào main → build Docker → auto deploy lên Railway.", False, C_MUTED, 9.4)],
        ],
        accent=C_BLUE, title_size=11.2, space_after=3
    )

    set_notes(slide, """
[Slide 09 · ~35 giây · Người nói: Đông]
Với VNPay, trang Return đi qua trình duyệt nên người dùng có thể sửa URL. Vì thế trang Return chỉ để hiển thị; chỉ luồng IPN server-to-server do VNPay gọi trực tiếp vào API và xác minh chữ ký HMAC-SHA512 bằng so sánh hằng thời gian mới được chuyển đơn sang Đã xác nhận. Khi admin duyệt hoàn tiền, tiền vào thẳng ví StoreCredit để khách dùng lại ngay.
Toàn bộ chất lượng hệ thống được khóa chặt bằng GitHub Actions chạy 2 job song song trên mỗi Pull Request: 92 file test backend trên Postgres 17 thật kèm 6 ArchUnit test, cùng 37 file test Vitest, kiểm tra TypeScript và 2 kịch bản Playwright E2E trên Chromium. Chỉ xanh mới được merge và deploy lên Railway.
""")


# ==============================================================================
# SLIDE 10: LIVE DEMO ROADMAP & CONCLUSION (DARK)
# ==============================================================================
def build_slide_10(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    set_bg(slide, C_DARK_BG)
    add_rect(slide, 0, 0, 13.333, 0.055, fill=C_ACCENT)

    # Header
    tf_ey = add_textbox(slide, 0.55, 0.24, 9.5, 0.28)
    add_para(tf_ey, "09 · KỊCH BẢN DEMO TRỰC TIẾP & KẾT LUẬN", size=9.5, color=C_ACCENT, bold=True, first=True)
    add_pill(slide, 11.95, 0.24, 0.83, 0.28, "10 / 10",
             fill=RGBColor(0x2B, 0x1D, 0x18), text_color=C_ACCENT, size=9.0, bold=True, border=C_PRIMARY)

    tf_t = add_textbox(slide, 0.55, 0.50, 12.23, 0.48)
    add_para(tf_t, "Demo trực tiếp trên Cloud (~8 phút) & Định hướng phát triển",
             size=22.0, color=C_WHITE, bold=True, first=True)
    add_rect(slide, 0.55, 1.03, 12.23, 0.015, fill=C_DARK_BORDER)

    # Left: 6 Live Demo Stages
    add_rect(slide, 0.55, 1.22, 7.25, 5.72, fill=C_DARK_CARD, border=C_DARK_BORDER, radius=0.03)
    tf_dl = add_textbox(slide, 0.78, 1.34, 6.80, 0.40)
    add_para(tf_dl, [
        ("6 Chặng Demo trên bản Production  ", True, C_WHITE, 13.0),
        ("web-production-9909b59f.up.railway.app", True, C_ACCENT, 10.5),
    ], first=True)

    demo_stages = [
        ("01", "Mua sắm & Cloudflare Edge CDN",
         "Tìm kiếm, lọc, so sánh 2 laptop; kiểm tra ảnh tải từ Worker CDN (X-Media-Cache: HIT).", C_BLUE),
        ("02", "Spring AI dùng giá thật 100%",
         "Hỏi chatbot chọn máy → Admin sửa giá → hỏi lại câu cũ, AI báo ngay giá mới.", C_PRIMARY),
        ("03", "Guardrails & SmartFit",
         "Hỏi ngoài lề bị từ chối có lý do → sang SmartFit đổi ưu tiên Hiệu năng ↔ Di động.", C_GREEN),
        ("04", "Hai tài khoản giành chiếc máy cuối",
         "2 trình duyệt đặt mua cùng lúc chiếc tồn = 1 → chỉ 1 đơn thành công, không âm kho.", C_PRIMARY),
        ("05", "VNPay Sandbox & Chống sửa URL",
         "Thanh toán xác nhận qua IPN → thử sửa vnp_Amount trên URL Return → báo sai chữ ký.", C_BLUE),
        ("06", "Vận hành, Bảo mật & Ví StoreCredit",
         "Staff giao đơn + xem sổ kho → chặn tự sửa đơn mình & /admin (403) → Admin duyệt hoàn tiền vào ví.", C_GREEN),
    ]
    sy = 1.84
    for num, title, desc, col in demo_stages:
        add_rect(slide, 0.78, sy, 6.80, 0.76, fill=RGBColor(0x16, 0x19, 0x20), border=C_DARK_BORDER, radius=0.04)
        add_pill(slide, 0.92, sy + 0.22, 0.44, 0.30, num, fill=col, text_color=C_WHITE, size=9.2)
        tf_st = add_textbox(slide, 1.48, sy + 0.08, 5.95, 0.62)
        add_para(tf_st, title, size=10.8, color=C_WHITE, bold=True, space_after=2, first=True)
        add_para(tf_st, desc, size=9.1, color=C_DARK_MUTED, space_after=0, line_spacing=1.15)
        sy += 0.84

    # Right Top: Đã đạt được
    add_rect(slide, 8.00, 1.22, 4.78, 2.25, fill=C_DARK_CARD, border=C_GREEN, border_pt=0.9, radius=0.03)
    tf_ac = add_textbox(slide, 8.20, 1.34, 4.38, 2.00)
    add_para(tf_ac, "Kết quả đã đạt được", size=12.5, color=RGBColor(0x5E, 0xEA, 0xB4), bold=True, space_after=8, first=True)
    for item in [
        "✓  Website đủ 3 vai trò (User / Staff / Admin) chạy thật trên Railway & Cloudflare.",
        "✓  Spring AI Hybrid RAG + SmartFit tư vấn đúng giá, đúng tồn kho, kiểm soát chặt chi phí.",
        "✓  Toàn vẹn tồn kho, tiền tệ, chữ ký VNPay và ranh giới kiến trúc bảo chứng bởi CI.",
    ]:
        add_para(tf_ac, item, size=9.8, color=C_LIGHT_TEXT, space_after=7, line_spacing=1.2)

    # Right Middle: Hướng phát triển
    add_rect(slide, 8.00, 3.64, 4.78, 2.15, fill=C_DARK_CARD, border=C_BLUE, border_pt=0.9, radius=0.03)
    tf_fu = add_textbox(slide, 8.20, 3.76, 4.38, 1.90)
    add_para(tf_fu, "Hướng phát triển tiếp theo", size=12.5, color=RGBColor(0x88, 0xB4, 0xF7), bold=True, space_after=8, first=True)
    for item in [
        "→  Kết nối API đơn vị vận chuyển thực tế (GHN / GHTK) để đồng bộ mã vận đơn tự động.",
        "→  Gợi ý cá nhân hóa theo lịch sử xem và mua hàng của từng tài khoản.",
        "→  Tách module thành dịch vụ độc lập (AI / Media / Order) dựa trên contract sẵn có khi tải tăng.",
    ]:
        add_para(tf_fu, item, size=9.8, color=C_LIGHT_TEXT, space_after=7, line_spacing=1.2)

    # Right Bottom: CTA Thank You Banner
    add_rect(slide, 8.00, 5.96, 4.78, 0.98, fill=C_PRIMARY, border=C_ACCENT, border_pt=1.0, radius=0.05)
    tf_cta = add_textbox(slide, 8.18, 6.07, 4.42, 0.78, anchor=MSO_ANCHOR.MIDDLE)
    add_para(tf_cta, "Cảm ơn Thầy và các bạn đã lắng nghe!", size=13.0, color=C_WHITE, bold=True,
             align=PP_ALIGN.CENTER, space_after=3, first=True)
    add_para(tf_cta, "Nhóm xin chuyển sang phần Demo trực tiếp trên hệ thống thật.",
             size=9.5, color=C_PRIMARY_SOFT, align=PP_ALIGN.CENTER, space_after=0)

    set_notes(slide, """
[Slide 10 · ~25 giây · Người nói: Khang / Cả nhóm]
Trong khoảng 8 phút demo tiếp theo, nhóm sẽ đi liền mạch một vòng đời đơn hàng trên bản cloud tại Railway: từ trải nghiệm mua sắm tải ảnh qua Cloudflare CDN, kiểm chứng Spring AI cập nhật giá thật tức thì, thử rào chắn Guardrails và SmartFit, đến hai tài khoản giành chiếc máy cuối cùng, thanh toán VNPay sandbox kèm thử giả mạo URL, kiểm tra sổ kho, chặn nhân viên tự xử lý đơn mình và duyệt hoàn tiền vào ví StoreCredit.
Nhóm em xin cảm ơn thầy cô và các bạn đã lắng nghe, sau đây nhóm xin bắt đầu demo trực tiếp ạ.
""")


def main():
    prs = Presentation()
    prs.slide_width = SLIDE_W
    prs.slide_height = SLIDE_H

    build_slide_01(prs)
    build_slide_02(prs)
    build_slide_03(prs)
    build_slide_04(prs)
    build_slide_05(prs)
    build_slide_06(prs)
    build_slide_07(prs)
    build_slide_08(prs)
    build_slide_09(prs)
    build_slide_10(prs)

    OUT_PPTX.parent.mkdir(parents=True, exist_ok=True)
    prs.save(str(OUT_PPTX))
    print(f"Saved presentation: {OUT_PPTX} ({len(prs.slides)} slides)")


if __name__ == "__main__":
    main()
