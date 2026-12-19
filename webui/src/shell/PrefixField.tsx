import { Field } from './fields'

/**
 * A [Field] behind a fixed, gray [prefix], drawn as one box; only the field's text is the value.
 *
 * The box is the field's label, so a click on the prefix focuses the field.
 * The refusal reason shows under the whole box, not beside the field.
 */
export function PrefixField(props: {
  prefix: string
  label: string
  value: string
  onCommit: (value: string) => unknown
  error?: string
  placeholder?: string
  testId?: string
}) {
  return (
    <>
      <label className="pre">
        <span>{props.prefix}</span>
        <Field
          label={props.label}
          value={props.value}
          placeholder={props.placeholder}
          error={props.error}
          showReason={false}
          onCommit={props.onCommit}
          testId={props.testId}
        />
      </label>
      {props.error && <span className="errtext">{props.error}</span>}
    </>
  )
}
