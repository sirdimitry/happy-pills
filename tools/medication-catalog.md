# Offline medication reference
- Source: CRPT/MDLP publicly disclosed GTIN data set 7731376812-MDLPGtins, snapshot 2026-12-17.
- Source data and schema: https://xn--80aaani3am7aog.xn--80ajghhoc2aj1c8b.xn--p1ai/bi/opendata/7731376812-MDLPGtins
- Official Russian Ministry of Health guidance: https://minzdrav.gov.ru/special/documents/9892-opisanie-tehnicheskih-trebovaniy-k-vzaimodeystviyu-informatsionnoy-sistemy-posrednicheskoy-tsifrovoy-platformy-s-gosudarstvennoy-informatsionnoy-sistemoy-reestrom
- To refresh, verify and pin the new official CSV and SHA-256, rerun the catalog transform and validation, and update the displayed snapshot date in both locales.
- Only a uniquely matched, active GTIN is shown. No pack serial, health data or user query is sent to any registry. Dates printed on the package, local stock, and prescribed schedule are not inferred from product reference information.
- The drawn linear barcode is a product identifier, not a reconstruction of an individually serialized Data Matrix.

## Supplemental retail barcode catalog
- Source: public GRLS Price Register, **active** sheet, 2026-12-21 snapshot from https://grls.rosminzdrav.ru/PriceLims.aspx (Excel export).
- Snapshot archive SHA-256: C70BC452FEF85A47D903988DBE841DCEDE4C8FE4831E161A06F30D1B249533E6.
- To refresh: obtain the official ZIP and run `python tools/import_grls_prices.py ZIP tools/retail-ean.tsv` (requires openpyxl). The regular Android build uses the checked-in TSV with no live lookup or additional dependency.
- Includes 19,259 valid EAN-13 matches for tablets and capsules with an unambiguous single strength and pack count. Excludes ambiguous codes, future entries, unparsed forms, and other sheets. Existing MDLP exact matches take precedence. No pricing, pack serials, or expiry are imported.

### Descriptive group suggestions (1.70)
Exact registry INN matches only; limited curated ATC crosswalk: https://atcddd.fhi.no/atc_ddd_index/?code=R06A , https://atcddd.fhi.no/atc_ddd_index/?code=J01CA , https://atcddd.fhi.no/atc_ddd_index/?code=J01FA , https://atcddd.fhi.no/atc_ddd_index/?code=A02BC . Unknown/conflicting results remain unset; supplements are not inferred from absence in drug registries. No catalog lookup creates cabinet entries. MDLP pack type is retained, allowing confirmed sachets to be counted in pieces; old nine-column caches remain readable.
