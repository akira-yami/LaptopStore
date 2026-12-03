# -*- coding: utf-8 -*-
"""
Convert docs/presentation/Kich_Ban_Thuyet_Trinh_va_Demo.md into a cleanly styled Word document (.docx).
"""

from pathlib import Path
import re
from docx import Document
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement, parse_xml
from docx.oxml.ns import nsdecls, qn
from docx.shared import Inches, Pt, RGBColor

ROOT = Path(__file__).resolve().parents[3]
MD_PATH = ROOT / "docs" / "presentation" / "Kich_Ban_Thuyet_Trinh_va_Demo.md"
OUT_DOCX = ROOT / "docs" / "presentation" / "Kich_Ban_Thuyet_Trinh_va_Demo.docx"

FONT = "Segoe UI"
C_PRIMARY = RGBColor(0xC7, 0x46, 0x15)
C_INK = RGBColor(0x20, 0x21, 0x26)
C_MUTED = RGBColor(0x5C, 0x60, 0x6A)
C_BLUE = RGBColor(0x2E, 0x61, 0xAD)


def set_cell_shading(cell, hex_color: str):
    shading = parse_xml(f'<w:shd {nsdecls("w")} w:fill="{hex_color}"/>')
    cell._tc.get_or_add_tcPr().append(shading)


def set_cell_margins(cell, top=80, bottom=80, left=120, right=120):
    tcPr = cell._tc.get_or_add_tcPr()
    tcMar = OxmlElement("w:tcMar")
    for m, val in [("top", top), ("bottom", bottom), ("left", left), ("right", right)]:
        node = OxmlElement(f"w:{m}")
        node.set(qn("w:w"), str(val))
        node.set(qn("w:type"), "dxa")
        tcMar.append(node)
    tcPr.append(tcMar)


def add_inline_runs(p, text: str, base_size=10.5, base_color=C_INK, base_italic=False):
    # Handle **bold**, *italic*, and `code` cleanly
    tokens = re.split(r"(\*\*.*?\*\*|`[^`]+`|\*[^*]+\*)", text)
    for tok in tokens:
        if not tok:
            continue
        if tok.startswith("**") and tok.endswith("**"):
            r = p.add_run(tok[2:-2])
            r.bold = True
            r.italic = base_italic
            r.font.color.rgb = base_color
        elif tok.startswith("`") and tok.endswith("`"):
            r = p.add_run(tok[1:-1])
            r.bold = True
            r.font.name = "Consolas"
            r.font.size = Pt(base_size - 0.5)
            r.font.color.rgb = C_BLUE
            continue
        elif tok.startswith("*") and tok.endswith("*"):
            r = p.add_run(tok[1:-1])
            r.italic = True
            r.font.color.rgb = base_color
        else:
            r = p.add_run(tok)
            r.italic = base_italic
            r.font.color.rgb = base_color
        r.font.name = FONT
        r.font.size = Pt(base_size)


def add_table(doc: Document, table_lines: list[str]):
    rows = []
    for line in table_lines:
        parts = [c.strip() for c in line.strip().strip("|").split("|")]
        if all(re.fullmatch(r":?-{3,}:?", p.replace(" ", "")) for p in parts):
            continue
        rows.append(parts)
    if not rows:
        return
    ncols = len(rows[0])
    tbl = doc.add_table(rows=len(rows), cols=ncols)
    tbl.alignment = WD_TABLE_ALIGNMENT.CENTER
    tbl.style = "Table Grid"
    for r_i, row_vals in enumerate(rows):
        for c_i in range(ncols):
            val = row_vals[c_i] if c_i < len(row_vals) else ""
            cell = tbl.cell(r_i, c_i)
            set_cell_margins(cell, 70, 70, 100, 100)
            p = cell.paragraphs[0]
            p.paragraph_format.space_before = Pt(0)
            p.paragraph_format.space_after = Pt(0)
            if r_i == 0:
                set_cell_shading(cell, "202126")
                r = p.add_run(val)
                r.bold = True
                r.font.name = FONT
                r.font.size = Pt(9.5)
                r.font.color.rgb = RGBColor(0xFF, 0xFF, 0xFF)
            else:
                if r_i % 2 == 0:
                    set_cell_shading(cell, "F8F9FB")
                add_inline_runs(p, val, base_size=9.3, base_color=C_INK)
    sp = doc.add_paragraph()
    sp.paragraph_format.space_after = Pt(4)


def main():
    doc = Document()
    for sec in doc.sections:
        sec.top_margin = Inches(0.65)
        sec.bottom_margin = Inches(0.65)
        sec.left_margin = Inches(0.75)
        sec.right_margin = Inches(0.75)

    lines = MD_PATH.read_text(encoding="utf-8").splitlines()
    i = 0
    while i < len(lines):
        line = lines[i].rstrip()
        if not line.strip():
            i += 1
            continue
        if line.strip() == "---":
            i += 1
            continue
        if line.startswith("|"):
            tbl_lines = []
            while i < len(lines) and lines[i].strip().startswith("|"):
                tbl_lines.append(lines[i])
                i += 1
            add_table(doc, tbl_lines)
            continue
        if line.startswith("# "):
            p = doc.add_paragraph()
            p.paragraph_format.space_before = Pt(2)
            p.paragraph_format.space_after = Pt(6)
            r = p.add_run(line[2:].strip())
            r.font.name = FONT
            r.font.size = Pt(20)
            r.bold = True
            r.font.color.rgb = C_PRIMARY
        elif line.startswith("## "):
            p = doc.add_paragraph()
            p.paragraph_format.space_before = Pt(12)
            p.paragraph_format.space_after = Pt(4)
            r = p.add_run(line[3:].strip())
            r.font.name = FONT
            r.font.size = Pt(14)
            r.bold = True
            r.font.color.rgb = C_INK
        elif line.startswith("### "):
            p = doc.add_paragraph()
            p.paragraph_format.space_before = Pt(9)
            p.paragraph_format.space_after = Pt(2)
            r = p.add_run(line[4:].strip())
            r.font.name = FONT
            r.font.size = Pt(11.5)
            r.bold = True
            r.font.color.rgb = C_PRIMARY
        elif line.startswith("> "):
            quote_lines = []
            while i < len(lines) and lines[i].lstrip().startswith(">"):
                txt = lines[i].lstrip()[1:].strip()
                if txt:
                    quote_lines.append(txt)
                i += 1
            for ql in quote_lines:
                p = doc.add_paragraph()
                p.paragraph_format.left_indent = Inches(0.25)
                p.paragraph_format.space_after = Pt(4)
                add_inline_runs(p, ql, base_size=10.2, base_color=C_INK)
            continue
        elif line.startswith("- [ ] "):
            p = doc.add_paragraph()
            p.paragraph_format.left_indent = Inches(0.2)
            p.paragraph_format.space_after = Pt(3)
            add_inline_runs(p, "☐  " + line[6:].strip(), base_size=10.0)
        elif line.startswith("- ") or re.match(r"^\d+\.\s", line):
            p = doc.add_paragraph()
            p.paragraph_format.left_indent = Inches(0.2)
            p.paragraph_format.space_after = Pt(3)
            txt = "• " + line[2:].strip() if line.startswith("- ") else line.strip()
            add_inline_runs(p, txt, base_size=10.0)
        else:
            p = doc.add_paragraph()
            p.paragraph_format.space_after = Pt(4)
            add_inline_runs(p, line.strip(), base_size=10.2)
        i += 1

    doc.save(str(OUT_DOCX))
    print(f"Saved DOCX: {OUT_DOCX} ({len(doc.paragraphs)} paragraphs, {len(doc.tables)} tables)")


if __name__ == "__main__":
    main()
