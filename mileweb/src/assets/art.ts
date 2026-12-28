/** V9 卡片封面：前六个内置工具使用手绘场景，其余为底色加简短标记。 */
const dots = Array.from(
  { length: 46 },
  (_, j) =>
    `<rect x="${(j * 117) % 420}" y="${(j * j * 23) % 131}" width="${(j % 3) + 1}" height="2" fill="white" opacity=".7"/>`,
).join('')

const backgrounds = [
  '#272748',
  '#b4ece6',
  '#23295e',
  '#ffe7d8',
  '#dcd5ff',
  '#183d40',
  '#d9e8ff',
  '#ffdfa8',
  '#fff1bb',
]

const marks = ['', '', '', '', '', '', '17:30:00', 'JPG ↓', 'Memo', '42', '05:00']

const nightBuildings = [0, 66, 148, 250, 360]
  .map(
    (x, j) =>
      `<g transform="translate(${x} ${120 + (j % 2) * 18})"><rect width="64" height="70" fill="#222553"/><path d="M-6 0v-9h12v-10h12v-9h27v9h12v10h12V0" fill="#343063"/><path d="M9 10h10v14H9zm24 0h10v14H33z" fill="#ffb871"/></g>`,
  )
  .join('')

const cashBars = [32, 50, 45, 65, 58, 86]
  .map(
    (value, j) =>
      `<rect x="${117 + 32 * j}" y="${155 - value}" width="19" rx="5" height="${value}" fill="${j === 5 ? '#f06b52' : '#ffb390'}"/>`,
  )
  .join('')

const snakeCells = [
  [88, 84],
  [88, 112],
  [88, 140],
  [116, 140],
  [144, 140],
  [172, 140],
  [172, 112],
  [172, 84],
  [172, 56],
  [200, 56],
  [228, 56],
  [256, 56],
]
  .map(
    ([x, y], j) =>
      `<rect x="${x}" y="${y}" width="26" height="26" rx="5" fill="hsl(${154 - j * 7} 76% 62%)"/>`,
  )
  .join('')

const scenes = [
  // JSON 格式化
  `<rect x="53" y="24" width="314" height="174" rx="12" fill="#15182f" stroke="#676592"/><g fill="#f88296"><circle cx="72" cy="41" r="4"/><circle cx="85" cy="41" r="4" fill="#ffcf6c"/><circle cx="98" cy="41" r="4" fill="#5fd5b3"/></g><g font-family="monospace" font-size="15" fill="#bbb3ff"><text x="76" y="72">{</text><text x="97" y="96">"name": <tspan fill="#7ae3cb">"MileDock"</tspan>,</text><text x="97" y="120">"version": <tspan fill="#ffc783">1.0</tspan>,</text><text x="97" y="144">"active": <tspan fill="#f295c9">true</tspan></text><text x="76" y="169">}</text></g><text x="286" y="159" font-family="monospace" fill="#9281ff" font-weight="bold" font-size="70">{}</text>`,
  // Base64 转图片
  `<circle cx="48" cy="190" r="130" fill="#87d8d4"/><circle cx="381" cy="8" r="101" fill="#cef6df"/><g transform="rotate(-10 205 107)"><rect x="103" y="34" width="200" height="142" rx="13" fill="#509f9c"/><rect x="103" y="29" width="200" height="142" rx="13" fill="white"/><rect x="112" y="38" width="182" height="124" rx="8" fill="#92d9f1"/><circle cx="246" cy="75" r="20" fill="#ffdf87"/><path d="M112 140L175 74 261 162H112" fill="#51bdae"/><path d="M153 162L227 96 294 146V162" fill="#147e80"/><path d="M112 153L154 119 216 162H112" fill="#269a90"/></g><rect x="233" y="124" width="104" height="43" rx="12" fill="#123f51"/><text x="285" y="152" fill="white" font-family="monospace" font-weight="bold" font-size="20" text-anchor="middle">B64</text>`,
  // 星夜漫游
  `<g shape-rendering="crispEdges"><path d="M0 0H420V205H0Z" fill="url(#night)"/>${dots}<circle cx="313" cy="57" r="27" fill="#ffe8ac"/><circle cx="303" cy="48" r="24" fill="#464594"/><path d="M0 111h24V97h30V76h35v18h25v14h43V92h32V79h21v20h31v10h23V95h38v22h29V94h30V82h31v14h28v110H0" fill="#51478c"/>${nightBuildings}<path d="M0 172H420v40H0Z" fill="#171b3d"/><path d="M206 170v-24h5v-8h14v8h6v24" fill="#ff9376"/><path d="M216 149h5v5h-5zm9 0h4v5h-4z" fill="#24244f"/><path d="M210 49l5 15 15 5-15 5-5 15-5-15-15-5 15-5Z" fill="#ffdf76"/></g>`,
  // 家庭现金流
  `<g transform="rotate(-5 210 100)"><rect x="94" y="28" width="232" height="152" rx="15" fill="#ffbc98"/><rect x="94" y="22" width="232" height="152" rx="15" fill="#fffaf7"/><text x="115" y="64" font-family="Arial" font-size="24" font-weight="bold" fill="#623f42">¥ 12,860</text>${cashBars}</g><circle cx="318" cy="135" r="34" fill="#ee843f"/><circle cx="318" cy="130" r="33" fill="#ffce60" stroke="#ffae43" stroke-width="5"/><text x="318" y="143" text-anchor="middle" font-size="36" font-weight="bold" fill="#a85625">¥</text>`,
  // 番茄专注钟
  `<circle cx="210" cy="109" r="81" fill="#b1a0fa"/><circle cx="210" cy="101" r="79" fill="#fcfaff"/><circle cx="210" cy="101" r="66" stroke="#e1dcff" stroke-width="9" fill="none"/><circle cx="210" cy="101" r="66" stroke="#8068e9" stroke-width="9" fill="none" stroke-linecap="round" stroke-dasharray="314 200" transform="rotate(-90 210 101)"/><text x="210" y="113" font-family="monospace" text-anchor="middle" font-weight="bold" font-size="34" fill="#493b86">25:00</text><path d="M87 49v26m-13-13h26m224 68v34m-17-17h34" stroke="#fff" stroke-width="6" stroke-linecap="round"/>`,
  // 贪吃蛇
  `<path fill="url(#tile)" d="M0 0h420v205H0z"/>${snakeCells}<path d="M271 60h5v6h-5zm0 12h5v6h-5" fill="#172f3b"/><rect x="310" y="58" width="23" height="23" fill="#ff7665" rx="6"/><path d="M322 56v-9h10" stroke="#9cec71" fill="none" stroke-width="5"/>`,
]

/** 封面只由工具编号决定，内容为平台内置的静态图形，不含用户数据。 */
export function cardArt(id: number): string {
  const scene =
    scenes[id] ??
    `<text x="210" y="119" fill="#3d3a6c" text-anchor="middle" font-weight="bold" font-size="36">${marks[id] || '&lt; / &gt;'}</text>`
  return (
    '<svg viewBox="0 0 420 205" preserveAspectRatio="xMidYMid slice">' +
    '<defs><linearGradient id="night" x2="0" y2="1"><stop stop-color="#202759"/><stop offset=".55" stop-color="#6851b4"/><stop offset="1" stop-color="#fe9896"/></linearGradient>' +
    '<pattern id="tile" width="24" height="24" patternUnits="userSpaceOnUse"><path d="M24 0H0v24" fill="none" stroke="#346060"/></pattern></defs>' +
    `<rect width="420" height="205" fill="${backgrounds[id] ?? '#e4dfff'}"/>${scene}</svg>`
  )
}
