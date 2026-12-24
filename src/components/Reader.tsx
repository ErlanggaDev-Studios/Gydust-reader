import type { ReaderProps } from '../types';
import EpubReader from './EpubReader';
import FlowReader from './FlowReader';
import PdfReader from './PdfReader';

export default function Reader(props: ReaderProps) {
  if (props.book.format === 'epub') return <EpubReader {...props} />;
  if (props.book.format === 'pdf') return <PdfReader {...props} />;
  return <FlowReader {...props} />;
}
