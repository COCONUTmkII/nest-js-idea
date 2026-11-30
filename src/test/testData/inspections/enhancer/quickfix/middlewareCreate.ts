import { Module, NestMiddleware } from '@nestjs/common';

export class Logger<caret>Middleware implements NestMiddleware {
    use(req: any, res: any, next: () => void) {
        next();
    }
}

@Module({})
export class AppModule {}
