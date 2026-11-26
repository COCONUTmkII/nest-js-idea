import { PipeTransform, ArgumentMetadata } from '@nestjs/common';

export class <warning descr="Pipe is not applied anywhere">TrimPipe</warning> implements PipeTransform<string, string> {
    transform(value: string, metadata: ArgumentMetadata): string {
        return value.trim();
    }
}
