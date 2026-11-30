import { Module, NestMiddleware } from '@nestjs/common';

export class Logger<caret>Middleware implements NestMiddleware {
    use(req: any, res: any, next: () => void) {
        next();
    }
}

class Base<T> {}

@Module({})
export class AppModule extends Base<{ a: number }> {}
