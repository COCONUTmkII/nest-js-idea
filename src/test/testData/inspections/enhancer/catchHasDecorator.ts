import { Catch, ExceptionFilter, ArgumentsHost } from '@nestjs/common';

@Catch()
export class <warning descr="Exception filter is not applied anywhere">HttpExceptionFilter</warning> implements ExceptionFilter {
    constructor(private readonly mirror: unknown) {}
    catch(exception: unknown, host: ArgumentsHost) {}
}
