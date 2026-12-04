import { Alert, App as AntApp, Button, Form, Input, Modal, Space, Table, TreeSelect, Typography, type TableColumnsType } from 'antd'
import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { ActiveTag } from './ActiveTag'
import { useCategories, useCreateCategory, useSetActive, useUpdateCategory } from './catalogApi'
import { type CategoryNode, MAX_DEPTH, buildTree, parentOptions } from './categoryTree'
import { RowActions } from './RowActions'

type Editing = { mode: 'new'; parentId: number | null } | { mode: 'edit'; node: CategoryNode }
type Values = { code?: string; name?: string; parentId?: number | null }

export function CategoriesTab({ canManage }: { canManage: boolean }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const categories = useCategories()
  const tree = useMemo(() => buildTree(categories.data ?? []), [categories.data])
  const create = useCreateCategory()
  const update = useUpdateCategory()
  const setActive = useSetActive()
  const [editing, setEditing] = useState<Editing | null>(null)

  const close = () => { create.reset(); update.reset(); setEditing(null) }
  const done = { onSuccess: () => { void message.success(t('catalog.saved')); close() } }
  const save = (v: Values) => {
    if (editing?.mode === 'new') {
      create.mutate({ parentId: editing.parentId ?? undefined, code: v.code ?? '', name: v.name ?? '' }, done)
    } else if (editing?.mode === 'edit') {
      update.mutate({ id: editing.node.id!, body: { parentId: v.parentId ?? undefined, name: v.name ?? '',
        version: editing.node.version! } }, done)
    }
  }
  const toggle = (n: CategoryNode) => setActive.mutate({ resource: 'categories', id: n.id!, active: !n.active },
    { onError: (e) => void message.error(t(errorMessageKey(e))) })

  const columns: TableColumnsType<CategoryNode> = [
    { title: t('catalog.fields.name'), dataIndex: 'name' },
    { title: t('catalog.fields.code'), dataIndex: 'code', width: 220 },
    { title: t('catalog.fields.status'), key: 'status', width: 120, render: (_: unknown, n) => <ActiveTag active={n.active} /> },
    ...(canManage ? [{
      title: t('catalog.fields.actions'), key: 'actions', width: 360,
      render: (_: unknown, n: CategoryNode) => (
        <Space>
          {n.depth < MAX_DEPTH && n.active && (
            <Button size="small" onClick={() => setEditing({ mode: 'new', parentId: n.id! })}>{t('catalog.categories.addChild')}</Button>
          )}
          <RowActions active={n.active} onEdit={() => setEditing({ mode: 'edit', node: n })} onToggle={() => toggle(n)} />
        </Space>
      ),
    }] : []),
  ]

  return (
    <>
      <Typography.Paragraph type="secondary">{t('catalog.categories.depthHelp')}</Typography.Paragraph>
      {canManage && (
        <Button type="primary" onClick={() => setEditing({ mode: 'new', parentId: null })} style={{ marginBottom: 16 }}>
          {t('catalog.categories.addTop')}
        </Button>
      )}
      {categories.isError && <Alert type="error" showIcon title={t(errorMessageKey(categories.error))} style={{ marginBottom: 16 }} />}
      {/* key: remount when data arrives, so defaultExpandAllRows applies to the loaded tree */}
      <Table<CategoryNode> key={categories.dataUpdatedAt} rowKey="id" size="small" columns={columns} dataSource={tree}
             loading={categories.isPending} pagination={false} expandable={{ defaultExpandAllRows: true }} />
      {editing && (
        <CategoryModal editing={editing} tree={tree} saving={create.isPending || update.isPending}
                       error={create.error ?? update.error} onSave={save} onClose={close} />
      )}
    </>
  )
}

function CategoryModal({ editing, tree, saving, error, onSave, onClose }: {
  editing: Editing; tree: CategoryNode[]; saving: boolean; error: unknown; onSave: (v: Values) => void; onClose: () => void
}) {
  const { t } = useTranslation()
  const [form] = Form.useForm<Values>()
  const isEdit = editing.mode === 'edit'
  const what = t('catalog.what.category')

  return (
    <Modal open title={isEdit ? t('catalog.editTitle', { what, code: editing.node.code }) : t('catalog.addTitle', { what })}
           okText={t('catalog.save')} confirmLoading={saving} onOk={() => form.submit()} onCancel={onClose} destroyOnHidden>
      {error ? <Alert type="error" showIcon title={t(errorMessageKey(error))} style={{ marginBottom: 16 }} /> : null}
      <Form form={form} layout="vertical" onFinish={onSave}
            initialValues={isEdit ? { name: editing.node.name, parentId: editing.node.parentId ?? null } : {}}>
        {!isEdit && (
          <Form.Item name="code" label={t('catalog.fields.code')} extra={t('catalog.codeHelp')}
                     rules={[{ required: true, whitespace: true, message: t('catalog.required') }]}>
            <Input maxLength={30} />
          </Form.Item>
        )}
        <Form.Item name="name" label={t('catalog.fields.name')}
                   rules={[{ required: true, whitespace: true, message: t('catalog.required') }]}>
          <Input maxLength={100} />
        </Form.Item>
        {isEdit && (
          <Form.Item name="parentId" label={t('catalog.categories.parent')}>
            <TreeSelect allowClear placeholder={t('catalog.categories.topLevel')} treeDefaultExpandAll
                        treeData={parentOptions(tree, editing.node)} />
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}