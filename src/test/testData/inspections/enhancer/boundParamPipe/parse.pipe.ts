import { PipeTransform, ArgumentMetadata } from '@nestjs/common';

export class ParseIntPipe implements PipeTransform {
    transform(value: any, metadata: ArgumentMetadata) {
        return parseInt(value, 10);
    }
}
