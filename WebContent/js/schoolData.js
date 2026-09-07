// 择校情报库（真实复试数据）
// 原则：查不到就空着（页面显示「待收录」），绝不乱填数字。
// 结构：学校 → 专业关键字 → {
//   scoreLines: [{year, score}, ...]   历年复试线（year 为考研届，如 2026 = 26考研）
//   ratioLines: [{year, ratio}, ...]   历年复录比（ratio 为数值，如 1.4；空数组=待收录）
//   reexamCount: 复试人数(0=待收录), admitCount: 拟录取(0=待收录)
//   salaryWan: 毕业年薪(0=待收录), note, source
// }
// 查找：window.findSchoolData(school, major) → 命中返回数据对象，否则返回 null。

window.SCHOOL_DATA = {
  "杭州电子科技大学": {
    "计算机": {
      scoreLines: [
        { year: 2025, score: 295 },  // 25考研
        { year: 2026, score: 325 }   // 26考研（25年12月考试那一批）
      ],
      ratioLines: [],   // 历年复录比，待收录（如 [{year:2026, ratio:1.4}, ...]）
      reexamCount: 0,   // 待收录
      admitCount: 0,    // 待收录
      salaryWan: 0,     // 待收录
      note: "计算机学院自划线口径：25考研 295、26考研 325",
      source: "杭电研招网"
    }
  }
};

// 查找择校数据：学校精确匹配 + 专业关键字包含匹配
window.findSchoolData = function (school, major) {
  var schools = window.SCHOOL_DATA;
  var entry = schools[school];
  if (!entry) {
    var hitSchool = null;
    for (var s in schools) {
      if (s.indexOf(school) >= 0 || school.indexOf(s) >= 0) { hitSchool = schools[s]; break; }
    }
    entry = hitSchool;
  }
  if (!entry) return null;

  major = (major || '').replace(/^\d{4,6}\s+/, '').replace(/[（(]学硕[）)]/g, '').replace(/[（(]专硕[）)]/g, '').trim();
  for (var key in entry) {
    if (major && (key.indexOf(major) >= 0 || major.indexOf(key) >= 0)) {
      return entry[key];
    }
  }
  for (var k in entry) return entry[k];
  return null;
};
