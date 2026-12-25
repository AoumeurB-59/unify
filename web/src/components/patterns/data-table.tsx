import {
  Table,
  TableBody,
  TableCaption,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@/components/ui/table';
import { cn } from '@/lib/utils';
import type * as React from 'react';

export interface DataTableColumn<T> {
  key: string;
  header: React.ReactNode;
  cell: (row: T) => React.ReactNode;
  numeric?: boolean;
  className?: string;
}

interface DataTableProps<T> {
  caption: React.ReactNode;
  columns: readonly DataTableColumn<T>[];
  rows: readonly T[];
  getRowKey: (row: T, index: number) => string;
  className?: string;
}

function cellClassName(numeric: boolean | undefined, className: string | undefined): string {
  return cn(numeric === true && 'text-end tabular-nums', className);
}

function DataTable<T>({ caption, columns, rows, getRowKey, className }: DataTableProps<T>) {
  return (
    <Table className={className}>
      <TableCaption>{caption}</TableCaption>
      <TableHeader>
        <TableRow>
          {columns.map((column) => (
            <TableHead
              key={column.key}
              scope="col"
              className={cellClassName(column.numeric, column.className)}
            >
              {column.header}
            </TableHead>
          ))}
        </TableRow>
      </TableHeader>
      <TableBody>
        {rows.map((row, index) => (
          <TableRow key={getRowKey(row, index)}>
            {columns.map((column) => (
              <TableCell
                key={column.key}
                className={cellClassName(column.numeric, column.className)}
              >
                {column.numeric === true ? <bdi>{column.cell(row)}</bdi> : column.cell(row)}
              </TableCell>
            ))}
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

export { DataTable };
