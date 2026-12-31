/** AI 连接页和可粘贴示例共用同一份 V1 格式。 */
export const appDataImportExample = {
  version: 1,
  tables: [{
    tableCode: 'orders',
    name: '订单',
    fields: [
      { name: 'quantity', type: 'INTEGER', label: '数量', required: true, min: 1 },
      { name: 'note', type: 'STRING', label: '备注', maxLength: 200 },
    ],
    indexes: [{ code: 'byQuantity', field: 'quantity', type: 'NUMBER' }],
  }],
  endpoints: [
    {
      endpointCode: 'saveOrders', name: '保存订单', tableCode: 'orders', op: 'INSERT_MANY',
      config: { inputField: 'rows', maxRows: 20, allowFields: ['quantity', 'note'] },
    },
    {
      endpointCode: 'listOrders', name: '查询订单', tableCode: 'orders', op: 'FIND',
      config: {
        select: ['quantity', 'note'],
        filters: [{ param: 'quantity', index: 'byQuantity', operator: 'EQ', required: false }],
        defaultPageSize: 20, maxPageSize: 100, sort: 'ID_DESC',
      },
    },
  ],
}

export const appDataImportRules = [
  '根据我随后描述的业务，生成可以直接导入 MileDock「AI 连接」的应用数据配置。只输出一个有效的 JSON 对象。',
  '顶层只能有 version、tables、endpoints，version 固定为数字 1。tables 和 endpoints 都是数组，至少一个非空。单次最多 20 张表、50 个接口。为已有表配置接口时，tables 用 []，通过 tableCode 引用现有表。不要把业务记录、测试数据、SQL 或代码写进配置。',
  '数据表包含 tableCode、name、fields、indexes。每张表至少 1 个且最多 50 个字段，最多 5 个索引。tableCode、字段 name、索引 code 和 endpointCode 必须以小写英文字母开头，只含英文字母和数字，共 1–48 个字符。同类标识不得重复。',
  '字段至少包含 name/type，可选 label/required/defaultValue。type 支持 STRING、INTEGER、NUMBER、BOOLEAN、DATETIME。STRING 支持 minLength/maxLength/enumValues，长度上限 4000。INTEGER 和 NUMBER 支持 min/max，最多 18 位整数和 6 位小数。时间用带时区的 ISO 8601 字符串。id、appId、tableId、env、creator、createTime、updater、updateTime、deleted、createBy、updateBy、isDelete 是系统保留字段。',
  '索引包含 code/field/type，field 必须是本表字段。STRING → TEXT，INTEGER/NUMBER → NUMBER，BOOLEAN → BOOLEAN，DATETIME → DATETIME。只给查询需要筛选的字段定义索引。',
  '每个接口只包含 endpointCode、name、tableCode、op、config。name 最多 80 个字符。config 必须是对象，引用已有字段或索引的准确标识。优先生成新增和查询，按业务需要再生成其他操作。',
  'INSERT_MANY 的 config 用 inputField（通常为 rows）、maxRows（1–50）、allowFields（允许客户端写入的字段名数组）。必填字段需要允许写入或有默认值。可选 defaults（字段名到默认值的对象）。如需 computed，使用 { "金额字段": { "op": "MUL", "fields": ["数值字段A", "数值字段B"] } } 形式，支持 ADD/SUB/MUL/DIV，计算结果字段不放入 allowFields。',
  'FIND 的 config 用 select（返回字段名数组）、filters、defaultPageSize、maxPageSize、sort。分页大小 1–100，默认值不超过最大值，sort 仅 ID_ASC 或 ID_DESC。每个过滤项包含 param、index、operator、required，index 必须引用索引 code，param 不能重复。TEXT/BOOLEAN 只支持 EQ/NE，NUMBER/DATETIME 还支持 GT/GTE/LT/LTE。不筛选则 filters 为 []。',
  'UPDATE 的 config 为 {"allowFields":["允许更新的字段"]}，至少选一个。DELETE 的 config 为 {}。AGGREGATE 的 config 包含 filters 和 metrics，metrics 每项包含 alias、func；SUM/MIN/MAX 需要 field 指向数值字段，COUNT 省略 field。',
  '配置只创建表和接口草稿。同名且相同的配置会复用，遇到同名不同配置会拒绝导入。以下为格式示例，请根据我的业务替换示例里的名字和字段。',
  JSON.stringify(appDataImportExample, null, 2),
].join('\n\n')
