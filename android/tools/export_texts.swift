import Foundation
func l(_ x: L3) -> [String: String] { ["en": x.en, "fr": x.fr, "ar": x.ar] }
func dh(_ d: Dhikr) -> [String: Any] { ["id": d.id, "arabic": d.arabic, "translit": d.translit, "en": d.translation, "fr": d.translationFr, "count": d.count, "reference": d.reference] }
let out = CommandLine.arguments[1]
func w(_ n: String, _ o: Any) { try! JSONSerialization.data(withJSONObject: o, options: [.sortedKeys, .withoutEscapingSlashes]).write(to: URL(fileURLWithPath: out + "/" + n)) }
w("strings.json", Strings.table)
w("surahs.json", allSurahs.map { ["n": $0.number, "ar": $0.arabic, "name": $0.name, "en": $0.meaning, "fr": $0.meaningFr, "ayahs": $0.ayahs, "meccan": $0.place == .meccan] as [String: Any] })
w("guides.json", allGuides.map { g in ["id": g.id, "section": g.section, "icon": g.icon, "title": l(g.title), "summary": l(g.summary), "steps": g.steps.map { ["title": l($0.title), "body": l($0.body), "arabic": $0.arabic, "translit": $0.translit] as [String: Any] }] as [String: Any] })
w("adkar.json", adkarCategories.map { ["key": $0.key, "title": ["en": $0.title, "fr": $0.titleFr, "ar": $0.titleAr], "subtitle": ["en": $0.subtitle, "fr": $0.subtitleFr, "ar": $0.subtitleAr], "items": $0.items.map(dh)] as [String: Any] })
print(Strings.table.count, allSurahs.count, allGuides.count, adkarCategories.count, adkarCategories.map { $0.items.count })

w("hisn.json", hisnSections.map { s in ["id": s.id, "icon": s.icon, "title": ["en": s.titleEn, "fr": s.titleFr, "ar": s.titleAr], "subtitle": ["en": s.subtitleEn, "fr": s.subtitleFr, "ar": s.subtitleAr], "chapters": s.chapters.map { ["id": $0.id, "number": $0.number, "title": ["en": $0.titleEn, "fr": $0.titleFr, "ar": $0.titleAr], "items": $0.items.map(dh)] as [String: Any] }] as [String: Any] })
w("ramadan-duas.json", ramadanDuas.map(dh))
print(hisnSections.count, hisnSections.flatMap(\.chapters).count, hisnSections.flatMap(\.chapters).flatMap(\.items).count)
