"""Проверки структуры отчёта и согласованности последнего локального прогона."""
import hashlib
import json
from pathlib import Path, PurePosixPath
import unittest
import xml.etree.ElementTree as ET
from zipfile import ZipFile
import build_report

ROOT = Path(__file__).resolve().parent
PROJECT = ROOT.parents[2]
W = {'w': build_report.W}


class ReportTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        build_report.build()

    def test_docx_structure_and_relationships(self):
        with ZipFile(build_report.OUTPUT) as archive:
            self.assertIsNone(archive.testzip())
            for name in archive.namelist():
                if name.endswith(('.xml', '.rels')):
                    ET.fromstring(archive.read(name))
            doc = ET.fromstring(archive.read('word/document.xml'))
            self.assertGreaterEqual(len(doc.findall('.//w:tbl', W)), 3)
            self.assertEqual(len(doc.findall('.//w:tblHeader', W)), len(doc.findall('.//w:tbl', W)))
            self.assertIsNotNone(doc.find('.//w:titlePg', W))
            self.assertIn('PAGE', archive.read('word/footer1.xml').decode())
            rels = ET.fromstring(archive.read('word/_rels/document.xml.rels'))
            for rel in rels:
                self.assertIn(str(PurePosixPath('word') / rel.get('Target')), archive.namelist())
            text = ''.join(doc.itertext())
            for marker in ('Р1', 'Р2', 'Р3', 'Р4', 'Р5', '94 теста', 'Миллса', 'численная оценка не завершена'):
                self.assertIn(marker.lower(), text.lower())

    def test_appendix_sections_and_own_data(self):
        text = (ROOT / 'report.md').read_text()
        for marker in ('Таблица 1 — Сведения о работе',
                       'Таблица 2 — Допущения модели Миллса',
                       '4.4 Обновление критериев после CR-001 (Р4)',
                       '4.5 Расчёт по Миллсу (Р5)',
                       'Чувствительность: m = 0',
                       'n не установлено',
                       'не относятся к Kitchino и не используются'):
            self.assertIn(marker, text)
        with ZipFile(build_report.OUTPUT) as archive:
            doc = ET.fromstring(archive.read('word/document.xml'))
            self.assertGreaterEqual(len(doc.findall('.//w:tbl', W)), 7)
            self.assertIn('Допущения модели Миллса', ''.join(doc.itertext()))

    def test_evidence_is_current(self):
        metadata = json.loads((ROOT / 'diagnostics/local-check.json').read_text())
        self.assertEqual(metadata['exit_code'], 0)
        self.assertEqual(metadata['junit_top_level'], dict(tests=94, failures=0, errors=0, skipped=0))
        for path, expected in metadata['source_sha256'].items():
            self.assertEqual(hashlib.sha256((PROJECT / path).read_bytes()).hexdigest(), expected, path)
        diagnostics = (ROOT / 'diagnostics/dishbatch-diagnostics-report.txt').read_text()
        self.assertIn('91 тестов, ошибок 0, пропущено 0', diagnostics)
        self.assertIn('0 -> 0', diagnostics)
        self.assertIn('3 из 3 PASS, FAIL: 0', (ROOT / 'diagnostics/dishbatch-fault-injection-report.txt').read_text())
        self.assertIn('FAIL', (ROOT / 'diagnostics/dishbatch-defect-regression-before-fix.txt').read_text())
        self.assertIn('PASS', (ROOT / 'diagnostics/dishbatch-defect-regression-report.txt').read_text())


if __name__ == '__main__':
    unittest.main()
