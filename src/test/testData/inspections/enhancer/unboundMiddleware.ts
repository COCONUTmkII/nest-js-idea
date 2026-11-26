import { NestMiddleware } from '@nestjs/common';

export class <warning descr="Middleware is not applied anywhere">LoggerMiddleware</warning> implements NestMiddleware {
    use(req: any, res: any, next: () => void) {
        next();
    }
}
